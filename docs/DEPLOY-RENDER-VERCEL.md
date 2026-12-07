# Deploy TrustVault with Render and Vercel

This keeps the existing React, Spring Boot, and MySQL application. Vercel serves the UI and proxies `/api/*` to Render, so the browser uses one origin for API calls, session cookies, and CSRF protection. Render runs the API. MySQL and S3 remain external persistent services.

## Important service limitations

- Render does not provide managed MySQL. Use a MySQL 8.0/8.4 service that Render can reach over TLS. The provider must allow the Flyway migrator to create tables and triggers and grant the runtime account table-level permissions (including `GRANT OPTION` on the application schema). Render-managed PostgreSQL is not compatible with this app's MySQL schema and triggers.
- Render Free web services sleep after inactivity and have ephemeral local filesystems. This deployment stores documents and audit checkpoints in private S3 buckets and sessions/data in MySQL; do not switch these stores to local disk for deployment. Expect a cold start after idle periods. Free services are for previews/hobby use, not production workloads.
- The frontend proxy target defaults to `https://trustvault-api.onrender.com`. If Render assigns a different service hostname, update `frontend/vercel.json` before deploying Vercel.
- AWS S3 is used only for object storage, not compute. A Render service cannot use an EC2 IAM role; create a dedicated IAM user whose access key is limited to the two buckets and actions in `deploy/aws/iam-policy.json`.

## 1. Prepare persistent services

### MySQL

Create a database named `trustvault` on a MySQL 8.0/8.4 provider. Create:

- `tv_migrator`: schema owner used by Flyway. It needs the ability to create/alter tables, create triggers, and grant the limited table privileges in `backend/src/main/resources/db/migration/V4__grant_app_user.sql`.
- `tv_app`: runtime account. Initially it needs only enough access to connect; Flyway V4 grants its table privileges. It must not be a schema owner or have update/delete access to audit tables.

Use the provider's TLS hostname, port, and CA-trusted server certificate. The Render blueprint sets `DB_SSL_MODE=VERIFY_IDENTITY`; do not weaken TLS verification to make an invalid certificate pass.

Do not use the test database or local development passwords in the cloud. Never expose the database port to the public internet; allow connections only from the hosting provider's documented outbound addresses if your database provider supports IP restrictions.

### S3

Create two private buckets in the same AWS region:

1. A document bucket with public access blocked and default encryption enabled.
2. An audit-anchor bucket with public access blocked, encryption enabled, and S3 Object Lock configured before use. Configure default retention to match your retention requirements.

Attach a dedicated IAM policy based on `deploy/aws/iam-policy.json`, substituting the two bucket names. Grant document object read/write/delete only under `docs/`, and audit checkpoint read/write only under `checkpoints/`. Create an access key for that IAM user; never use root credentials.

## 2. Push the project to GitHub

Create a private GitHub repository and push the project source. Include `render.yaml` and `frontend/vercel.json`. Do not commit `.env`, access keys, database passwords, `target/`, `node_modules/`, or uploaded data.

## 3. Deploy the backend to Render

1. In Render, choose **New → Blueprint** and connect the GitHub repository containing `render.yaml`.
2. Select the `trustvault-api` service. Keep its region close to the database. The Blueprint uses the Free plan by default; change it to a paid plan for always-on availability.
3. Enter the prompted environment variables in the Render dashboard:
   - `DB_HOST`, `DB_APP_PASSWORD`, `DB_MIGRATOR_PASSWORD`
   - `AUDIT_HMAC_KEY` (generate a unique Base64 key with `openssl rand -base64 32`; keep it permanently)
   - `ADMIN_EMAIL`, `ADMIN_PASSWORD` (use a unique password of at least 12 characters)
   - `S3_BUCKET`, `ANCHOR_S3_BUCKET`
   - `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY`
4. Confirm the database certificate supports hostname verification. Keep `DB_SSL_MODE=VERIFY_IDENTITY` and `DB_ALLOW_PUBLIC_KEY_RETRIEVAL=false`.
5. Wait for `/actuator/health` to report `UP`. Flyway creates the schema on the first successful startup.
6. Copy the service's public `onrender.com` hostname. If it differs from the default hostname, replace the Vercel rewrite destination in `frontend/vercel.json`.

Keep all secrets in Render's environment settings. Do not add them to `render.yaml` or Git.

## 4. Deploy the frontend to Vercel

1. Import the same GitHub repository as a Vercel project.
2. Leave **Root Directory** at the repository root (`.`). The root `vercel.json` runs the Vite build in `frontend/` and publishes `frontend/dist`.
3. Confirm `vercel.json` points `/api/*` to the actual Render service hostname. No frontend API secret or CORS allow-list is needed: the rewrite keeps browser requests same-origin.
4. Deploy and open the Vercel URL. For a custom domain, add it in Vercel and use HTTPS.

If you already set Vercel's **Root Directory** to `frontend`, either change it back to the repository root and use the root `vercel.json`, or keep `frontend` and use `frontend/vercel.json` with Vite's normal build settings. Do not set Vercel's root to `backend`.

## 5. Verify the deployment

- Open the Vercel URL and confirm the existing UI loads.
- Check the Render service's `/actuator/health` endpoint; it should return `UP`.
- Register a test user, sign out, sign in, and confirm the session survives refresh.
- Upload and view a test document, share it, check permission restrictions, and revoke the share.
- Verify the audit chain in the admin audit page and confirm checkpoint objects appear in the anchor bucket.
- Confirm S3 objects are private and the database is not publicly reachable.
- Delete test documents and test accounts when validation is complete.

The backend listens on Render's injected `PORT`. Production cookies are Secure and HttpOnly; the Vercel same-origin rewrite is required for the existing session and CSRF flow.

## Troubleshooting

- **Vercel shows `FUNCTION_INVOCATION_FAILED` at `/`:** check the deployment build logs. Use the repository root as Vercel's Root Directory so it reads the root `vercel.json`; redeploy after changing the setting. The page itself should be static and must not run a backend function.
- **Vercel UI loads but API calls fail:** open `https://<your-render-service>.onrender.com/actuator/health` directly. It must return `{"status":"UP"}`. If it returns 503, confirm the Render service exists, has finished deploying, and has all required environment variables; a sleeping Free instance can take time to wake. Update the rewrite in `vercel.json` to match Render's actual public hostname, then redeploy Vercel.
