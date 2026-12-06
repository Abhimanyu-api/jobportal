package com.luv2code.jobportal.util;

import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;
import java.util.Locale;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

public class FileUploadUtil {

    public static void validateImage(MultipartFile multipartFile, long maxBytes) throws IOException {
        if (multipartFile == null || multipartFile.isEmpty()) {
            throw new IOException("Image file is empty");
        }
        if (multipartFile.getSize() > maxBytes) {
            throw new IOException("Image file exceeds the maximum allowed size");
        }

        String contentType = multipartFile.getContentType();
        if (!"image/jpeg".equalsIgnoreCase(contentType)
                && !"image/png".equalsIgnoreCase(contentType)) {
            throw new IOException("Only JPEG and PNG image files are supported");
        }

        byte[] signature;
        try (InputStream inputStream = multipartFile.getInputStream()) {
            signature = inputStream.readNBytes(8);
        } catch (IOException exception) {
            throw new IOException("Could not read image content", exception);
        }

        boolean png = signature.length >= 8
                && (signature[0] & 0xff) == 0x89
                && signature[1] == 0x50
                && signature[2] == 0x4e
                && signature[3] == 0x47
                && signature[4] == 0x0d
                && signature[5] == 0x0a
                && signature[6] == 0x1a
                && signature[7] == 0x0a;
        boolean jpeg = signature.length >= 2
                && (signature[0] & 0xff) == 0xff
                && (signature[1] & 0xff) == 0xd8;
        if (!png && !jpeg) {
            throw new IOException("Uploaded content is not a supported JPEG or PNG image");
        }

        BufferedImage image;
        try (InputStream inputStream = multipartFile.getInputStream()) {
            image = ImageIO.read(inputStream);
        } catch (IOException exception) {
            throw new IOException("Could not validate image content", exception);
        }
        if (image == null) {
            throw new IOException("Uploaded content is not a valid image");
        }
    }

    public static String saveFile(String uploadDir, String originalFilename, MultipartFile multipartFile) throws IOException {
        if (multipartFile == null || multipartFile.isEmpty()) {
            throw new IOException("Upload is empty");
        }

        validateOriginalFilename(originalFilename);
        String extension = validatedExtension(originalFilename);

        Path uploadPath;
        try {
            uploadPath = Paths.get(uploadDir).toAbsolutePath().normalize();
        } catch (RuntimeException exception) {
            throw new IOException("Invalid upload directory");
        }

        if (Files.isSymbolicLink(uploadPath)) {
            throw new IOException("Upload directory cannot be symbolic");
        }
        if (hasSymlinkComponent(uploadPath)) {
            throw new IOException("Upload directory contains a symbolic link");
        }
        Files.createDirectories(uploadPath);
        final Path realDirectory;
        try {
            realDirectory = uploadPath.toRealPath();
        } catch (IOException exception) {
            throw new IOException("Could not resolve upload directory", exception);
        }

        for (int attempt = 0; attempt < 100; attempt++) {
            String generatedName = UUID.randomUUID() + extension;
            Path destination = realDirectory.resolve(generatedName).normalize();

            if (!destination.startsWith(realDirectory)) {
                throw new IOException("Upload destination is outside the allowed directory");
            }

            try (InputStream inputStream = multipartFile.getInputStream()) {
                Files.copy(inputStream, destination);
                return generatedName;
            } catch (java.nio.file.FileAlreadyExistsException exception) {
                continue;
            } catch (IOException exception) {
                throw new IOException("Could not save uploaded file", exception);
            }
        }

        throw new IOException("Could not allocate a unique upload filename");
    }

    private static boolean hasSymlinkComponent(Path path) {
        Path absolute = path.toAbsolutePath().normalize();
        Path current = null;
        for (Path component : absolute) {
            current = current == null ? component : current.resolve(component);
            if (Files.isSymbolicLink(current)) {
                return true;
            }
        }
        return false;
    }

    private static void validateOriginalFilename(String originalFilename) throws IOException {
        if (originalFilename == null || originalFilename.isBlank()) {
            throw new IOException("Upload filename is required");
        }
        if (originalFilename.indexOf('/') >= 0
                || originalFilename.indexOf('\\') >= 0
                || ".".equals(originalFilename)
                || "..".equals(originalFilename)) {
            throw new IOException("Invalid upload filename");
        }

        Path filenamePath;
        try {
            filenamePath = Paths.get(originalFilename);
        } catch (RuntimeException exception) {
            throw new IOException("Invalid upload filename");
        }
        if (filenamePath.isAbsolute()
                || filenamePath.getNameCount() != 1
                || !filenamePath.getFileName().toString().equals(originalFilename)) {
            throw new IOException("Invalid upload filename");
        }
    }

    private static String validatedExtension(String originalFilename) throws IOException {
        int dotIndex = originalFilename.lastIndexOf('.');
        if (dotIndex <= 0 || dotIndex == originalFilename.length() - 1) {
            throw new IOException("Upload filename has no valid extension");
        }
        String extension = originalFilename.substring(dotIndex).toLowerCase(Locale.ROOT);
        if (!extension.matches("\\.[a-z0-9]{1,10}")) {
            throw new IOException("Upload filename has an invalid extension");
        }
        return extension;
    }
}
