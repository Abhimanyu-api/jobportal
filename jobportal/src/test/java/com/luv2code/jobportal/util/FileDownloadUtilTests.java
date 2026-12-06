package com.luv2code.jobportal.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class FileDownloadUtilTests {

    @TempDir
    Path tempDirectory;

    private final FileDownloadUtil fileDownloadUtil = new FileDownloadUtil();

    @Test
    void exactFilenameExists() throws Exception {
        Path resumeDirectory = Files.createDirectory(tempDirectory.resolve("candidate"));
        Files.writeString(resumeDirectory.resolve("resume.pdf"), "resume");

        Resource resource = fileDownloadUtil.getFileAsResourse(
                resumeDirectory.toString(),
                "resume.pdf"
        );

        assertNotNull(resource);
    }

    @Test
    void filenameDoesNotExist() throws Exception {
        Path resumeDirectory = Files.createDirectory(tempDirectory.resolve("candidate"));

        assertNull(fileDownloadUtil.getFileAsResourse(
                resumeDirectory.toString(),
                "missing.pdf"
        ));
    }

    @Test
    void prefixFilenameMustNotMatch() throws Exception {
        Path resumeDirectory = Files.createDirectory(tempDirectory.resolve("candidate"));
        Files.writeString(resumeDirectory.resolve("resume.pdf.backup"), "resume");

        assertNull(fileDownloadUtil.getFileAsResourse(
                resumeDirectory.toString(),
                "resume.pdf"
        ));
    }

    @Test
    void pathTraversalIsRejected() throws Exception {
        Path resumeDirectory = Files.createDirectory(tempDirectory.resolve("candidate"));
        Files.writeString(tempDirectory.resolve("outside.pdf"), "outside");

        assertNull(fileDownloadUtil.getFileAsResourse(
                resumeDirectory.toString(),
                "../outside.pdf"
        ));
    }

    @Test
    void absolutePathIsRejected() throws Exception {
        Path resumeDirectory = Files.createDirectory(tempDirectory.resolve("candidate"));
        Path outsideFile = Files.writeString(tempDirectory.resolve("outside.pdf"), "outside");

        assertNull(fileDownloadUtil.getFileAsResourse(
                resumeDirectory.toString(),
                outsideFile.toAbsolutePath().toString()
        ));
    }

    @Test
    void symlinkOutsideResumeDirectoryIsRejectedWhereSupported() throws Exception {
        Path resumeDirectory = Files.createDirectory(tempDirectory.resolve("candidate"));
        Path outsideFile = Files.writeString(tempDirectory.resolve("outside.pdf"), "outside");
        Path symlink = resumeDirectory.resolve("resume.pdf");

        try {
            Files.createSymbolicLink(symlink, outsideFile);
        } catch (UnsupportedOperationException | java.io.IOException exception) {
            return;
        }

        assertNull(fileDownloadUtil.getFileAsResourse(
                resumeDirectory.toString(),
                "resume.pdf"
        ));
    }

    @Test
    void repeatedCallsDoNotReusePreviousLookupResults() throws Exception {
        Path resumeDirectory = Files.createDirectory(tempDirectory.resolve("candidate"));
        Files.writeString(resumeDirectory.resolve("first.pdf"), "first");

        assertNotNull(fileDownloadUtil.getFileAsResourse(
                resumeDirectory.toString(),
                "first.pdf"
        ));

        assertNull(fileDownloadUtil.getFileAsResourse(
                resumeDirectory.toString(),
                "second.pdf"
        ));
    }

    @Test
    void missingDirectoryIsHandledSafely() throws Exception {
        assertNull(fileDownloadUtil.getFileAsResourse(
                tempDirectory.resolve("missing").toString(),
                "resume.pdf"
        ));
    }
}
