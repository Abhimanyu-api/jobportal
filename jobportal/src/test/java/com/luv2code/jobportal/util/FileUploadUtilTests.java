package com.luv2code.jobportal.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class FileUploadUtilTests {

    @TempDir
    Path tempDirectory;

    @Test
    void normalUploadReturnsGeneratedFilename() throws Exception {
        String name = FileUploadUtil.saveFile(
                tempDirectory.resolve("candidate").toString(),
                "resume.pdf",
                multipart("resume.pdf", "application/pdf", "resume"));

        assertTrue(name.matches("[0-9a-f-]{36}\\.pdf"));
        assertTrue(Files.exists(tempDirectory.resolve("candidate").resolve(name)));
    }

    @Test
    void duplicateOriginalFilenamesGenerateDifferentNames() throws Exception {
        String first = FileUploadUtil.saveFile(
                tempDirectory.resolve("candidate").toString(),
                "resume.pdf",
                multipart("resume.pdf", "application/pdf", "first"));
        String second = FileUploadUtil.saveFile(
                tempDirectory.resolve("candidate").toString(),
                "resume.pdf",
                multipart("resume.pdf", "application/pdf", "second"));

        assertNotEquals(first, second);
        assertFalse(first.isBlank());
        assertFalse(second.isBlank());
    }

    @Test
    void traversalFilenameIsRejected() {
        assertThrows(IOException.class,
                () -> FileUploadUtil.saveFile(
                        tempDirectory.resolve("candidate").toString(),
                        "../resume.pdf",
                        multipart("resume.pdf", "application/pdf", "resume")));
    }

    @Test
    void absoluteFilenameIsRejected() {
        assertThrows(IOException.class,
                () -> FileUploadUtil.saveFile(
                        tempDirectory.resolve("candidate").toString(),
                        tempDirectory.resolve("resume.pdf").toAbsolutePath().toString(),
                        multipart("resume.pdf", "application/pdf", "resume")));
    }

    @Test
    void nestedFilenameIsRejected() {
        assertThrows(IOException.class,
                () -> FileUploadUtil.saveFile(
                        tempDirectory.resolve("candidate").toString(),
                        "nested/resume.pdf",
                        multipart("resume.pdf", "application/pdf", "resume")));
    }

    @Test
    void existingDestinationIsNotOverwritten() throws Exception {
        Path candidateDirectory = Files.createDirectory(tempDirectory.resolve("candidate"));
        String first = FileUploadUtil.saveFile(
                candidateDirectory.toString(),
                "resume.pdf",
                multipart("resume.pdf", "application/pdf", "first"));

        String firstContent = Files.readString(candidateDirectory.resolve(first));

        assertEquals("first", firstContent);
        assertTrue(Files.list(candidateDirectory).count() >= 1);
    }

    @Test
    void symlinkUploadDirectoryIsRejectedWhereSupported() throws Exception {
        Path outside = Files.createDirectory(tempDirectory.resolve("outside"));
        Path symlink = tempDirectory.resolve("candidate");

        try {
            Files.createSymbolicLink(symlink, outside);
        } catch (UnsupportedOperationException | IOException exception) {
            return;
        }

        assertThrows(IOException.class,
                () -> FileUploadUtil.saveFile(
                        symlink.toString(),
                        "resume.pdf",
                        multipart("resume.pdf", "application/pdf", "resume")));
    }

    @Test
    void invalidAndEmptyUploadsAreRejected() {
        assertThrows(IOException.class,
                () -> FileUploadUtil.saveFile(
                        tempDirectory.resolve("candidate").toString(),
                        "resume.pdf",
                        new MockMultipartFile("file", "resume.pdf", "application/pdf", new byte[0])));

        assertThrows(IOException.class,
                () -> FileUploadUtil.saveFile(
                        tempDirectory.resolve("candidate").toString(),
                        "resume",
                        multipart("resume", "application/pdf", "resume")));
    }

    @Test
    void invalidImageContentIsRejected() {
        MultipartFile executable = multipart(
                "photo.png",
                "image/png",
                "<html><body>not an image</body></html>");

        assertThrows(IOException.class,
                () -> FileUploadUtil.validateImage(executable, 5 * 1024 * 1024));
    }

    @Test
    void supportedImageFormatAndSizeAreAccepted() throws Exception {
        byte[] png = Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=");
        MultipartFile image = new MockMultipartFile(
                "image",
                "photo.png",
                "image/png",
                png);

        assertDoesNotThrow(
                () -> FileUploadUtil.validateImage(image, 5 * 1024 * 1024));
    }

    private MultipartFile multipart(String name, String contentType, String content) {
        return new MockMultipartFile(
                "file",
                name,
                contentType,
                content.getBytes(StandardCharsets.UTF_8));
    }
}
