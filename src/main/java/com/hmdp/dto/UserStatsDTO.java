package com.hmdp.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserStatsDTO {
    private long followingCount;
    private long fansCount;
    private long likedTotal;
    private int monthSignCount;
    private int monthPoints;
}
