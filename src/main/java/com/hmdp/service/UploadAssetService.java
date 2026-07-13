package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.UploadAssetDTO;
import com.hmdp.entity.UploadAsset;
import com.hmdp.mapper.UploadAssetMapper;
import com.hmdp.utils.UserHolder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class UploadAssetService extends ServiceImpl<UploadAssetMapper, UploadAsset> {

    private final Path uploadRoot;
    private final long maxBytes;

    public UploadAssetService(
            @Value("${hmdp.upload.directory}") String uploadDirectory,
            @Value("${hmdp.upload.max-bytes:5242880}") long maxBytes) {
        this.uploadRoot = Path.of(uploadDirectory).toAbsolutePath().normalize();
        this.maxBytes = maxBytes;
    }

    @Transactional
    public UploadAssetDTO store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("上传文件不能为空");
        }
        if (file.getSize() > maxBytes) {
            throw new IllegalArgumentException("图片不能超过5MB");
        }
        ImageType type = detectType(file);
        String uuid = UUID.randomUUID().toString();
        String relative = "blogs/" + uuid.charAt(0) + "/" + uuid.charAt(1)
                + "/" + uuid + "." + type.extension;
        Path target = safeResolve(relative);

        try {
            Files.createDirectories(target.getParent());
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
            }
            UploadAsset asset = new UploadAsset();
            asset.setOwnerUserId(UserHolder.getUser().getId());
            asset.setRelativePath(relative);
            asset.setContentType(type.contentType);
            asset.setFileSize(file.getSize());
            asset.setCreateTime(LocalDateTime.now());
            if (!save(asset)) {
                Files.deleteIfExists(target);
                throw new IllegalStateException("文件元数据保存失败");
            }
            return new UploadAssetDTO(asset.getId(), "/uploads/" + relative,
                    type.contentType, file.getSize());
        } catch (IOException e) {
            throw new IllegalStateException("文件保存失败", e);
        }
    }

    @Transactional
    public void deleteOwned(Long assetId) {
        UploadAsset asset = getById(assetId);
        if (asset == null) {
            throw new IllegalArgumentException("文件不存在");
        }
        boolean admin = "ADMIN".equals(UserHolder.getUser().getRole());
        if (!admin && !asset.getOwnerUserId().equals(UserHolder.getUser().getId())) {
            throw new SecurityException("无权删除该文件");
        }
        try {
            Files.deleteIfExists(safeResolve(asset.getRelativePath()));
        } catch (IOException e) {
            throw new IllegalStateException("文件删除失败", e);
        }
        removeById(assetId);
    }

    private Path safeResolve(String relative) {
        Path target = uploadRoot.resolve(relative).normalize();
        if (!target.startsWith(uploadRoot)) {
            throw new IllegalArgumentException("非法文件路径");
        }
        return target;
    }

    private ImageType detectType(MultipartFile file) {
        byte[] header = new byte[12];
        try (InputStream input = file.getInputStream()) {
            int length = input.read(header);
            if (length >= 3 && (header[0] & 0xff) == 0xff
                    && (header[1] & 0xff) == 0xd8 && (header[2] & 0xff) == 0xff) {
                return ImageType.JPEG;
            }
            if (length >= 8 && (header[0] & 0xff) == 0x89 && header[1] == 0x50
                    && header[2] == 0x4e && header[3] == 0x47) {
                return ImageType.PNG;
            }
            if (length >= 12 && header[0] == 'R' && header[1] == 'I'
                    && header[2] == 'F' && header[3] == 'F'
                    && header[8] == 'W' && header[9] == 'E'
                    && header[10] == 'B' && header[11] == 'P') {
                return ImageType.WEBP;
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("无法读取上传文件", e);
        }
        throw new IllegalArgumentException("仅支持 JPEG、PNG 和 WebP 图片");
    }

    private enum ImageType {
        JPEG("jpg", "image/jpeg"), PNG("png", "image/png"), WEBP("webp", "image/webp");
        private final String extension;
        private final String contentType;
        ImageType(String extension, String contentType) {
            this.extension = extension;
            this.contentType = contentType;
        }
    }
}
