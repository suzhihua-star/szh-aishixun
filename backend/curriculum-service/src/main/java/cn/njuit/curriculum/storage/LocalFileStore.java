package cn.njuit.curriculum.storage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 本地卷文件存储：文件名取自内容摘要，扩展名仅保留字母数字，天然防路径穿越。
 *
 * <p>实现来源：T038。
 */
@Component
public class LocalFileStore {

    private final Path root;

    public LocalFileStore(@Value("${app.storage.root:./data/cases}") String rootDir) {
        this.root = Paths.get(rootDir).toAbsolutePath().normalize();
    }

    public Path save(String sha256Hex, String extension, byte[] content) {
        String ext = sanitizeExtension(extension);
        Path bucket = root.resolve(sha256Hex.substring(0, 2));
        Path target = bucket.resolve(sha256Hex + ext).normalize();
        if (!target.startsWith(root)) {
            throw new IllegalArgumentException("非法的存储路径");
        }
        try {
            Files.createDirectories(bucket);
            Files.write(target, content);
            return target;
        } catch (IOException ex) {
            throw new UncheckedIOException("写入文件失败：" + target, ex);
        }
    }

    public Path root() {
        return root;
    }

    private String sanitizeExtension(String extension) {
        if (extension == null || extension.isEmpty()) {
            return "";
        }
        String ext = extension.startsWith(".") ? extension.substring(1) : extension;
        return ext.matches("[A-Za-z0-9]{1,10}") ? "." + ext.toLowerCase() : "";
    }
}
