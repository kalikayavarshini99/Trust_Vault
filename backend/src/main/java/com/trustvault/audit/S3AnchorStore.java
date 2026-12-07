package com.trustvault.audit;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Object;

/**
 * Production anchor: a separate bucket with S3 Object Lock (default retention configured on
 * the bucket). The instance role may only PutObject there, so it can add checkpoints but
 * never delete or replace a locked one.
 */
public class S3AnchorStore implements AnchorStore {

    private static final String PREFIX = "checkpoints/";

    private final S3Client s3;
    private final String bucket;

    public S3AnchorStore(S3Client s3, String bucket) {
        this.s3 = s3;
        this.bucket = bucket;
    }

    @Override
    public void write(Checkpoint checkpoint) {
        s3.putObject(PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(PREFIX + checkpoint.objectName())
                        .contentType("text/plain")
                        .build(),
                RequestBody.fromString(checkpoint.serialize(), StandardCharsets.UTF_8));
    }

    @Override
    public List<Checkpoint> readAll() {
        List<Checkpoint> result = new ArrayList<>();
        ListObjectsV2Request request = ListObjectsV2Request.builder().bucket(bucket).prefix(PREFIX).build();
        for (S3Object object : s3.listObjectsV2Paginator(request).contents()) {
            String text = s3.getObjectAsBytes(GetObjectRequest.builder().bucket(bucket).key(object.key()).build())
                    .asUtf8String();
            result.add(Checkpoint.parse(text));
        }
        return result;
    }
}
