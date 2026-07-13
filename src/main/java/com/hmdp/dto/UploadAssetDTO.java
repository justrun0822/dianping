package com.hmdp.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class UploadAssetDTO {
    private Long id;
    private String url;
    private String contentType;
    private Long size;
}
