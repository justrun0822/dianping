package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("tb_upload_asset")
public class UploadAsset {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long ownerUserId;
    private String relativePath;
    private String contentType;
    private Long fileSize;
    private LocalDateTime createTime;
}
