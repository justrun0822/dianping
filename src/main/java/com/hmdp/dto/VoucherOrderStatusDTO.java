package com.hmdp.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class VoucherOrderStatusDTO {
    private Long orderId;
    private String status;
}
