package com.dassault_systemes.dsis.boeing.jbdtainteg.services.impl;
import java.io.*;
import java.nio.file.*;
import java.util.zip.*;

/**
 * Extracts .mdzip files from a source directory.
 * .mdzip files are ZIP archives used by MagicDraw/Cameo Systems Modeler.
 */
public class BOE_MdzipExtractor {

    public static String unzip_MDZIP(String strPath) {
    	String SOURCE_DIR = strPath;
    	String OUTPUT_DIR = strPath+File.separator+"Extract";
        File sourceFolder = new File(SOURCE_DIR);
        File outputFolder = new File(OUTPUT_DIR);

        if (!sourceFolder.exists() || !sourceFolder.isDirectory()) {
            System.err.println("Source directory does not exist: " + SOURCE_DIR);
            return "";
        }

        // Create output directory if it doesn't exist
        if (!outputFolder.exists()) {
            outputFolder.mkdirs();
        }

        // Find all .mdzip files in the source directory
        File[] mdzipFiles = sourceFolder.listFiles((dir, name) -> name.toLowerCase().endsWith(".mdzip"));

        if (mdzipFiles == null || mdzipFiles.length == 0) {
            System.out.println("No .mdzip files found in: " + SOURCE_DIR);
            return "";
        }

        System.out.println("Found " + mdzipFiles.length + " .mdzip file(s) to extract.");
        System.out.println("=".repeat(60));

        for (File mdzipFile : mdzipFiles) {
            extractMdzip(mdzipFile, outputFolder);
        }

        System.out.println("=".repeat(60));
        System.out.println("Extraction complete.");
        
        return OUTPUT_DIR;
    }

    /**
     * Extracts a single .mdzip file into a subfolder named after the file.
     */
    private static void extractMdzip(File mdzipFile, File outputBaseDir) {
        
        System.out.println("\nExtracting: " + mdzipFile.getName());
        System.out.println("  -> " + outputBaseDir.getAbsolutePath());

        int fileCount = 0;

        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(mdzipFile)))) {
            ZipEntry entry;

            while ((entry = zis.getNextEntry()) != null) {
                File outputFile = newFile(outputBaseDir, entry);

                if (entry.isDirectory()) {
                    // Create directory
                    if (!outputFile.isDirectory() && !outputFile.mkdirs()) {
                        throw new IOException("Failed to create directory: " + outputFile);
                    }
                } else {
                    // Ensure parent directories exist
                    File parent = outputFile.getParentFile();
                    if (!parent.isDirectory() && !parent.mkdirs()) {
                        throw new IOException("Failed to create directory: " + parent);
                    }

                    // Write file content
                    try (BufferedOutputStream bos = new BufferedOutputStream(new FileOutputStream(outputFile))) {
                        byte[] buffer = new byte[8192];
                        int bytesRead;
                        while ((bytesRead = zis.read(buffer)) != -1) {
                            bos.write(buffer, 0, bytesRead);
                        }
                    }
                    fileCount++;
                    System.out.println("    Extracted: " + entry.getName() + " (" + formatSize(outputFile.length()) + ")");
                }

                zis.closeEntry();
            }

            System.out.println("  Total files extracted: " + fileCount);

        } catch (IOException e) {
            System.err.println("  ERROR extracting " + mdzipFile.getName() + ": " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Guards against Zip Slip vulnerability by validating the output path.
     */
    private static File newFile(File destinationDir, ZipEntry zipEntry) throws IOException {
        File destFile = new File(destinationDir, zipEntry.getName());

        String destDirPath = destinationDir.getCanonicalPath();
        String destFilePath = destFile.getCanonicalPath();

        if (!destFilePath.startsWith(destDirPath + File.separator)) {
            throw new IOException("Entry is outside of the target dir: " + zipEntry.getName());
        }

        return destFile;
    }

    /**
     * Formats file size into a human-readable string.
     */
    private static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024.0);
        return String.format("%.1f MB", bytes / (1024.0 * 1024.0));
    }
}
