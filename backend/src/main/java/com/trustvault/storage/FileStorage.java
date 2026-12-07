package com.trustvault.storage;

import java.io.IOException;
import java.io.InputStream;

/**
 * Private byte storage. Keys come only from {@link StorageKeys#newKey()}; nothing a client
 * sends is ever used as a key or a path.
 */
public interface FileStorage {

    void put(String key, byte[] content, String contentType) throws IOException;

    /** @throws java.nio.file.NoSuchFileException when the object does not exist */
    InputStream open(String key) throws IOException;

    void delete(String key) throws IOException;
}
