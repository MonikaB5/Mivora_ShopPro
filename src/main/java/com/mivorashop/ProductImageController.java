package com.mivorashop;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.UUID;
import java.util.Iterator;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import jakarta.servlet.http.HttpSession;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class ProductImageController {

    private static final long MAX_IMAGE_SIZE = 5 * 1024 * 1024;

    private final UserRepository users;
    private final Path uploadDirectory;

    public ProductImageController(
            UserRepository users,
            @Value("${app.upload-dir:uploads}") String uploadDirectory) {
        this.users = users;
        this.uploadDirectory = Path.of(uploadDirectory).toAbsolutePath().normalize();
    }

    @PostMapping(
            value = "/api/seller/product-images",
            consumes = "multipart/form-data")
    public Map<String, String> upload(
            @RequestPart("file") MultipartFile file,
            HttpSession session) throws IOException {
        ApiSupport.requireApprovedSeller(session, users);

        if (file.isEmpty() || file.getSize() > MAX_IMAGE_SIZE) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Choose an image no larger than 5 MB");
        }

        String extension = validateImage(file);

        Files.createDirectories(uploadDirectory);
        String filename = UUID.randomUUID() + extension;
        Path destination = uploadDirectory.resolve(filename).normalize();
        if (!destination.getParent().equals(uploadDirectory)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Invalid image filename");
        }
        try (var input = file.getInputStream()) {
            Files.copy(input, destination, StandardCopyOption.REPLACE_EXISTING);
        }
        return Map.of("imageUrl", "/uploads/" + filename);
    }

    private String validateImage(MultipartFile file) throws IOException {
        String contentType = file.getContentType();
        try (InputStream input = file.getInputStream();
                ImageInputStream image = ImageIO.createImageInputStream(input)) {
            if (image == null) {
                throw invalidImage();
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(image);
            if (!readers.hasNext()) {
                throw invalidImage();
            }

            ImageReader reader = readers.next();
            try {
                reader.setInput(image, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > 5000 || height > 5000) {
                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "Image dimensions must not exceed 5000 by 5000 pixels");
                }
                String format = reader.getFormatName().toLowerCase();
                if ("png".equals(format) && "image/png".equals(contentType)) {
                    return ".png";
                }
                if (("jpeg".equals(format) || "jpg".equals(format))
                        && "image/jpeg".equals(contentType)) {
                    return ".jpg";
                }
                throw invalidImage();
            } finally {
                reader.dispose();
            }
        }
    }

    private ResponseStatusException invalidImage() {
        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Only valid PNG and JPEG images are supported");
    }

}
