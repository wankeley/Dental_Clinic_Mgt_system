package com.dentaflow.file;

import com.dentaflow.config.AppProperties;
import com.dentaflow.exception.BadRequestException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.UUID;

/**
 * File storage service — handles upload, download, and validation.
 * Files are stored outside the classpath in a configurable directory.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FileStorageService {

    private final AppProperties appProperties;
    private Path uploadPath;

    @PostConstruct
    public void init() {
        try {
            this.uploadPath = Paths.get(appProperties.getFiles().getUploadDir()).toAbsolutePath().normalize();
            Files.createDirectories(this.uploadPath);
            log.info("Upload directory initialized: {}", this.uploadPath);
        } catch (IOException e) {
            throw new RuntimeException("Could not create upload directory", e);
        }
    }

    /**
     * Store a file with a unique name under a subdirectory.
     * @return relative path to the stored file
     */
    public String store(MultipartFile file, String subDirectory) {
        validateFile(file);

        String originalFilename = StringUtils.cleanPath(file.getOriginalFilename());
        String extension = getExtension(originalFilename);
        String storedFilename = UUID.randomUUID() + "." + extension;

        try {
            Path targetDir = uploadPath.resolve(subDirectory);
            Files.createDirectories(targetDir);
            Path targetPath = targetDir.resolve(storedFilename);
            Files.copy(file.getInputStream(), targetPath, StandardCopyOption.REPLACE_EXISTING);
            log.info("Stored file: {} -> {}", originalFilename, targetPath);
            return subDirectory + "/" + storedFilename;
        } catch (IOException e) {
            throw new RuntimeException("Failed to store file: " + originalFilename, e);
        }
    }

    /**
     * Load a stored file as a Resource for download.
     */
    public Resource loadAsResource(String relativePath) {
        try {
            Path filePath = uploadPath.resolve(relativePath).normalize();
            Resource resource = new UrlResource(filePath.toUri());
            if (resource.exists() && resource.isReadable()) {
                return resource;
            }
            throw new BadRequestException("File not found: " + relativePath);
        } catch (MalformedURLException e) {
            throw new BadRequestException("File not found: " + relativePath);
        }
    }

    /**
     * Delete a stored file.
     */
    public boolean delete(String relativePath) {
        try {
            Path filePath = uploadPath.resolve(relativePath).normalize();
            return Files.deleteIfExists(filePath);
        } catch (IOException e) {
            log.error("Failed to delete file: {}", relativePath, e);
            return false;
        }
    }

    private void validateFile(MultipartFile file) {
        if (file.isEmpty()) {
            throw new BadRequestException("File is empty");
        }

        if (file.getSize() > appProperties.getFiles().getMaxSizeBytes()) {
            throw new BadRequestException("File size exceeds the allowed limit of " +
                    (appProperties.getFiles().getMaxSizeBytes() / 1_048_576) + "MB");
        }

        String filename = file.getOriginalFilename();
        if (filename == null || filename.contains("..")) {
            throw new BadRequestException("Invalid filename");
        }

        String extension = getExtension(filename).toLowerCase();
        boolean allowed = Arrays.stream(appProperties.getFiles().getAllowedExtensions())
                .anyMatch(ext -> ext.equalsIgnoreCase(extension));
        if (!allowed) {
            throw new BadRequestException("File type not allowed: " + extension);
        }
    }

    private String getExtension(String filename) {
        int dotIndex = filename.lastIndexOf('.');
        if (dotIndex < 0) {
            return "";
        }
        return filename.substring(dotIndex + 1);
    }
}
