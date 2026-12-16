package com.backend.Sstorage.inventory.outbound.infrastructure;

import com.backend.Sstorage.common.error.InvalidRequestException;
import com.backend.Sstorage.common.error.ResourceNotFoundException;
import com.backend.Sstorage.inventory.outbound.application.EvidenceStoragePort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.nio.file.*;
import java.util.*;

@Component
public class LocalEvidenceStorageAdapter implements EvidenceStoragePort {
    private static final long MAX_SIZE = 10L * 1024L * 1024L;
    private final Path root;

    public LocalEvidenceStorageAdapter(
            @Value("${app.outbound.evidence-directory:./data/outbound-evidences}") String directory) {
        this.root = Path.of(directory).toAbsolutePath().normalize();
    }

    @Override
    public StoredFile store(UUID outboundId, MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new InvalidRequestException("EVIDENCE_FILE_REQUIRED", "Tệp minh chứng là bắt buộc.");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new InvalidRequestException("EVIDENCE_FILE_TOO_LARGE", "Tệp minh chứng tối đa 10 MB.");
        }
        byte[] header;
        try (InputStream input = file.getInputStream()) {
            header = input.readNBytes(16);
        }
        String contentType = detectContentType(header);
        String extension = extension(contentType);
        Path folder = root.resolve(outboundId.toString()).normalize();
        ensureInsideRoot(folder);
        Files.createDirectories(folder);
        String filename = UUID.randomUUID() + extension;
        Path target = folder.resolve(filename).normalize();
        ensureInsideRoot(target);
        try (InputStream input = file.getInputStream()) {
            Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
        }
        String original = Optional.ofNullable(file.getOriginalFilename()).orElse("evidence"+extension);
        original = Path.of(original).getFileName().toString();
        return new StoredFile(outboundId + "/" + filename, original, contentType, file.getSize());
    }

    @Override
    public Resource load(String storagePath) {
        Path file = resolve(storagePath);
        if (!Files.isRegularFile(file)) {
            throw new ResourceNotFoundException("EVIDENCE_FILE_NOT_FOUND", "Không tìm thấy tệp minh chứng.");
        }
        return new FileSystemResource(file);
    }

    @Override
    public void delete(String storagePath) throws IOException {
        Files.deleteIfExists(resolve(storagePath));
    }

    private Path resolve(String storagePath) {
        Path file = root.resolve(storagePath).normalize();
        ensureInsideRoot(file);
        return file;
    }

    private void ensureInsideRoot(Path path) {
        if (!path.startsWith(root)) throw new IllegalArgumentException("Đường dẫn lưu trữ không hợp lệ.");
    }

    private String detectContentType(byte[] bytes) {
        if (bytes.length >= 4 && bytes[0] == (byte)0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47)
            return "image/png";
        if (bytes.length >= 3 && bytes[0] == (byte)0xFF && bytes[1] == (byte)0xD8 && bytes[2] == (byte)0xFF)
            return "image/jpeg";
        if (bytes.length >= 12 && new String(bytes, 0, 4).equals("RIFF") && new String(bytes, 8, 4).equals("WEBP"))
            return "image/webp";
        if (bytes.length >= 4 && new String(bytes, 0, 4).equals("%PDF")) return "application/pdf";
        throw new InvalidRequestException("UNSUPPORTED_EVIDENCE_FILE", "Chỉ chấp nhận PNG, JPEG, WebP hoặc PDF.");
    }

    private String extension(String type) {
        return switch (type) {
            case "image/png" -> ".png";
            case "image/jpeg" -> ".jpg";
            case "image/webp" -> ".webp";
            case "application/pdf" -> ".pdf";
            default -> throw new IllegalArgumentException("Loại tệp không hợp lệ.");
        };
    }
}
