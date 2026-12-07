package com.trustvault.storage;

import java.io.InputStream;
import java.nio.file.NoSuchFileException;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

/**
 * Private S3 storage. The bucket blocks all public access and the app never creates
 * presigned URLs: every byte is streamed through the authorising backend.
 * Credentials come from the EC2 instance role, never from configuration files.
 */
public class S3FileStorage implements FileStorage {

    private final S3Client s3;
    private final String bucket;

    public S3FileStorage(S3Client s3, String bucket) {
        this.s3 = s3;
        this.bucket = bucket;
    }

    @Override
    public void put(String key, byte[] content, String contentType) {
        s3.putObject(PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(StorageKeys.requireValid(key))
                        .contentType(contentType)
                        .build(),
                RequestBody.fromBytes(content));
    }

    @Override
    public InputStream open(String key) throws NoSuchFileException {
        try {
            return s3.getObject(GetObjectRequest.builder().bucket(bucket).key(StorageKeys.requireValid(key)).build());
        } catch (NoSuchKeyException e) {
            throw new NoSuchFileException(key);
        }
    }

    @Override
    public void delete(String key) {
        s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(StorageKeys.requireValid(key)).build());
    }
}
