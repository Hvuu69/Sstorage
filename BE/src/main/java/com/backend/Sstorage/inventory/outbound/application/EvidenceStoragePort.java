package com.backend.Sstorage.inventory.outbound.application;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

public interface EvidenceStoragePort {
    StoredFile store(UUID outboundId, MultipartFile file) throws IOException;
    Resource load(String storagePath);
    void delete(String storagePath) throws IOException;

    record StoredFile(String storagePath, String originalFilename, String contentType, long size) {}
}
