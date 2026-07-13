package com.hmdp.controller;

import com.hmdp.dto.Result;
import com.hmdp.service.UploadAssetService;
import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Validated
@RestController
@RequestMapping("/upload")
public class UploadController {

    private final UploadAssetService uploadAssetService;

    public UploadController(UploadAssetService uploadAssetService) {
        this.uploadAssetService = uploadAssetService;
    }

    @PostMapping("/blog")
    public Result uploadImage(@RequestParam("file") MultipartFile image) {
        return Result.ok(uploadAssetService.store(image));
    }

    @DeleteMapping("/blog/{assetId}")
    public Result deleteBlogImage(@PathVariable @Positive Long assetId) {
        uploadAssetService.deleteOwned(assetId);
        return Result.ok();
    }
}
