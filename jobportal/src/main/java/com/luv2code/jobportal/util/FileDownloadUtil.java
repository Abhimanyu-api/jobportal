package com.luv2code.jobportal.util;

import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

@Component
public class FileDownloadUtil {

    public Resource getFileAsResourse(String downloadDir, String fileName) throws IOException{
        if (fileName == null || fileName.isBlank()
                || fileName.indexOf('/') >= 0
                || fileName.indexOf('\\') >= 0
                || ".".equals(fileName)
                || "..".equals(fileName)) {
            return null;
        }

        final Path requestedPath;
        try {
            requestedPath = Paths.get(fileName);
        } catch (RuntimeException exception) {
            return null;
        }

        if (requestedPath.isAbsolute()
                || requestedPath.getNameCount() != 1
                || !requestedPath.getFileName().toString().equals(fileName)) {
            return null;
        }

        Path permittedDirectory;
        try {
            permittedDirectory = Paths.get(downloadDir).toAbsolutePath().normalize();
        } catch (RuntimeException exception) {
            return null;
        }

        if (!Files.isDirectory(permittedDirectory)) {
            return null;
        }

        final Path resolvedFile = permittedDirectory
                .resolve(requestedPath)
                .normalize();

        if (!resolvedFile.startsWith(permittedDirectory)) {
            return null;
        }

        try {
            Path realDirectory = permittedDirectory.toRealPath();
            Path realFile = resolvedFile.toRealPath();

            if (!realFile.startsWith(realDirectory)
                    || !Files.isRegularFile(realFile)
                    || !realFile.getFileName().toString().equals(fileName)) {
                return null;
            }

            return new UrlResource(realFile.toUri());
        } catch (java.nio.file.NoSuchFileException exception) {
            return null;
        }
    }
}
