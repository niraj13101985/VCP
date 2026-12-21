package com.vcp.localauth.common;

import com.vcp.localauth.config.VcpProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/**
 * File I/O service using hashed subfolder storage.
 * <p>
 * Replicates the Node.js storage layout where files are placed under:
 * <pre>
 *   STORE_PATH / &lt;2-char hash&gt; / &lt;6-char hash&gt; / &lt;uuid&gt;_&lt;originalname&gt;
 * </pre>
 * For supplier packages the subfolder is prefixed with {@code supplier/}:
 * <pre>
 *   STORE_PATH / supplier / &lt;2-char hash&gt; / &lt;6-char hash&gt; / &lt;uuid&gt;_&lt;originalname&gt;
 * </pre>
 * The SHA-256 hash is derived from the entity ID + current timestamp + random value,
 * matching the Node.js {@code hashedSubfolder()} function.
 */
@Service
public class FileStorageService {

    private static final Logger log = LoggerFactory.getLogger(FileStorageService.class);

    private final Path storePath;

    public FileStorageService(VcpProperties props) {
        String configuredPath = props.getFileStorage().getStorePath();
        this.storePath = configuredPath != null
                ? Paths.get(configuredPath)
                : Paths.get(System.getProperty("user.dir"), "storage");
    }

    /**
     * Returns the root store path.
     */
    public Path getStorePath() {
        return storePath;
    }

    // ── Hashed subfolder generation ──────────────────────────────────────

    /**
     * Generate a hashed subfolder path: {@code <2-char>/<6-char>/}.
     * Uses SHA-256 of {@code entityId + timestamp + random} for distribution,
     * matching the Node.js {@code hashedSubfolder(packageId)} function.
     *
     * @param entityId the package or entity ID used as seed
     * @return relative subfolder path (e.g. "a3/b1c2d3")
     */
    public String hashedSubfolder(String entityId) {
        String input = entityId + System.currentTimeMillis() + Math.random();
        String hex = sha256Hex(input);
        return Paths.get(hex.substring(0, 2), hex.substring(2, 8)).toString();
    }

    /**
     * Generate a hashed subfolder path prefixed with "supplier/".
     * Matches the Node.js supplier file storage pattern.
     *
     * @param entityId the supplier package ID used as seed
     * @return relative subfolder path (e.g. "supplier/a3/b1c2d3")
     */
    public String hashedSupplierSubfolder(String entityId) {
        String input = entityId + System.currentTimeMillis() + Math.random();
        String hex = sha256Hex(input);
        return Paths.get("supplier", hex.substring(0, 2), hex.substring(2, 8)).toString();
    }

    // ── File operations ──────────────────────────────────────────────────

    /**
     * Store a file from an {@link InputStream} into a hashed subfolder.
     *
     * @param entityId     the entity ID for subfolder hashing
     * @param originalName the original file name
     * @param inputStream  the file content
     * @return the relative file path (from store root) suitable for DB storage
     * @throws IOException if the write fails
     */
    public String storeFile(String entityId, String originalName, InputStream inputStream) throws IOException {
        String subFolder = hashedSubfolder(entityId);
        return storeFileInSubfolder(subFolder, originalName, inputStream);
    }

    /**
     * Store a supplier file from an {@link InputStream} into a supplier-prefixed hashed subfolder.
     *
     * @param entityId     the supplier package ID for subfolder hashing
     * @param originalName the original file name
     * @param inputStream  the file content
     * @return the relative file path (from store root)
     * @throws IOException if the write fails
     */
    public String storeSupplierFile(String entityId, String originalName, InputStream inputStream) throws IOException {
        String subFolder = hashedSupplierSubfolder(entityId);
        return storeFileInSubfolder(subFolder, originalName, inputStream);
    }

    /**
     * Store a file into a specific subfolder within the store path.
     *
     * @param subFolder    the relative subfolder path
     * @param originalName the original file name
     * @param inputStream  the file content
     * @return the relative file path (from store root)
     * @throws IOException if the write fails
     */
    private String storeFileInSubfolder(String subFolder, String originalName, InputStream inputStream) throws IOException {
        Path dir = storePath.resolve(subFolder);
        Files.createDirectories(dir);

        // <uuid>_<originalname> — matches Node.js naming convention
        String storedName = UUID.randomUUID() + "_" + originalName;
        Path target = dir.resolve(storedName);

        Files.copy(inputStream, target, StandardCopyOption.REPLACE_EXISTING);
        log.debug("Stored file: {}", target);

        // Return relative path from store root (what goes into the DB)
        return Paths.get(subFolder, storedName).toString();
    }

    /**
     * Resolve a relative file path (from DB) to an absolute path on disk.
     *
     * @param relativePath the relative path stored in the database
     * @return absolute path to the file
     */
    public Path resolve(String relativePath) {
        return storePath.resolve(relativePath);
    }

    /**
     * Check whether a file exists on disk.
     *
     * @param relativePath the relative path stored in the database
     * @return true if the file exists
     */
    public boolean exists(String relativePath) {
        return Files.exists(resolve(relativePath));
    }

    /**
     * Open an {@link InputStream} for reading a stored file.
     *
     * @param relativePath the relative path stored in the database
     * @return input stream of the file
     * @throws IOException if the file cannot be opened
     */
    public InputStream readFile(String relativePath) throws IOException {
        return Files.newInputStream(resolve(relativePath));
    }

    /**
     * Copy a stored file to a destination path (e.g. MFTS outbound folder).
     *
     * @param relativePath    the relative path stored in the database
     * @param destinationPath the absolute destination path
     * @throws IOException if the copy fails
     */
    public void copyTo(String relativePath, Path destinationPath) throws IOException {
        Files.createDirectories(destinationPath.getParent());
        Files.copy(resolve(relativePath), destinationPath, StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * Delete a stored file from disk.
     *
     * @param relativePath the relative path stored in the database
     * @return true if the file was deleted, false if it did not exist
     * @throws IOException if deletion fails for a reason other than non-existence
     */
    public boolean deleteFile(String relativePath) throws IOException {
        Path file = resolve(relativePath);
        return Files.deleteIfExists(file);
    }

    /**
     * Ensure a directory exists, creating it recursively if needed.
     *
     * @param dirPath the directory path to ensure
     * @throws IOException if directory creation fails
     */
    public void ensureDirectory(Path dirPath) throws IOException {
        Files.createDirectories(dirPath);
    }

    // ── Internal ─────────────────────────────────────────────────────────

    /**
     * Compute SHA-256 hex digest of the given input string.
     */
    private String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 is guaranteed by the Java spec — should never happen
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
