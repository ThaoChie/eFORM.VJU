package vn.edu.drl.backend.service.impl;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.drl.backend.service.interfaces.StorageService;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import jakarta.annotation.PostConstruct;

@Service
@ConditionalOnProperty(name = "storage.provider", havingValue = "local", matchIfMissing = false)
public class LocalFileSystemStorageService implements StorageService {
    private final Path rootLocation = Paths.get("/tmp/drl-storage");

    @PostConstruct
    public void init() {
        try {
            Files.createDirectories(rootLocation.resolve("proofs"));
            Files.createDirectories(rootLocation.resolve("signatures"));
            Files.createDirectories(rootLocation.resolve("signed-pdfs"));
        } catch (Exception e) {
            throw new RuntimeException("Could not initialize storage", e);
        }
    }

    @Override
    public String uploadFile(MultipartFile file, String bucketName) throws Exception {
        String original = file.getOriginalFilename();
        if (original == null) {
            original = "file";
        }
        String cleanName = original.replaceAll("[^a-zA-Z0-9._-]", "_");
        String filename = UUID.randomUUID().toString() + "_" + cleanName;
        Path destinationFile = rootLocation.resolve(bucketName).resolve(filename);
        Files.copy(file.getInputStream(), destinationFile, StandardCopyOption.REPLACE_EXISTING);
        return filename;
    }

    @Override
    public String uploadBytes(byte[] bytes, String bucketName, String contentType) throws Exception {
        String filename = UUID.randomUUID().toString();
        if ("application/pdf".equals(contentType)) {
            filename += ".pdf";
        } else if ("image/png".equals(contentType)) {
            filename += ".png";
        }
        Path destinationFile = rootLocation.resolve(bucketName).resolve(filename);
        Files.write(destinationFile, bytes);
        return filename;
    }

    @Override
    public String getPresignedUrl(String bucketName, String objectName) throws Exception {
        return "/api/v1/storage/" + bucketName + "/" + objectName;
    }

    @Override
    public byte[] getFileBytes(String bucketName, String objectName) throws Exception {
        Path file = rootLocation.resolve(bucketName).resolve(objectName);
        if (Files.exists(file)) {
            return Files.readAllBytes(file);
        }
        Path dir = rootLocation.resolve(bucketName);
        if (Files.exists(dir)) {
            try (java.util.stream.Stream<Path> stream = Files.list(dir)) {
                java.util.Optional<Path> match = stream
                        .filter(p -> p.getFileName().toString().contains(objectName) || objectName.contains(p.getFileName().toString()))
                        .findFirst();
                if (match.isPresent()) {
                    return Files.readAllBytes(match.get());
                }
            } catch (Exception ignored) {}
        }
        return new byte[0];
    }

    @Override
    public void deleteFile(String bucketName, String objectName) throws Exception {
        if (objectName == null || objectName.trim().isEmpty()) return;
        Path file = rootLocation.resolve(bucketName).resolve(objectName).normalize();
        if (file.startsWith(rootLocation.normalize())) {
            Files.deleteIfExists(file);
        }
    }
}
