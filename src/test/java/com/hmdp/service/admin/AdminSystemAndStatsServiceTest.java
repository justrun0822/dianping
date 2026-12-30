package com.hmdp.service.admin;

import com.hmdp.dto.admin.AdminSystemDTOs;
import com.hmdp.entity.AdminRole;
import com.hmdp.entity.AdminUser;
import com.hmdp.entity.Voucher;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.mapper.AdminRoleMapper;
import com.hmdp.mapper.AdminUserMapper;
import com.hmdp.mapper.ShopMapper;
import com.hmdp.mapper.ShopTypeMapper;
import com.hmdp.mapper.UserMapper;
import com.hmdp.mapper.VoucherMapper;
import com.hmdp.mapper.VoucherOrderMapper;
import com.hmdp.service.UvStatisticsService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminSystemAndStatsServiceTest {

    @Test
    void systemServiceHashesPasswordAndProtectsBuiltinAdminAndSuperRole() {
        AdminUserMapper adminUserMapper = mock(AdminUserMapper.class);
        AdminRoleMapper adminRoleMapper = mock(AdminRoleMapper.class);
        PasswordEncoder encoder = new BCryptPasswordEncoder();
        AdminAuthService authService = mock(AdminAuthService.class);
        AdminSystemService systemService = new AdminSystemService(
                adminUserMapper, adminRoleMapper, encoder, authService);

        AdminRole opsRole = new AdminRole().setId(2L).setName("运营管理员").setCode("OPS_ADMIN");
        when(adminRoleMapper.selectById(2L)).thenReturn(opsRole);
        when(adminUserMapper.selectCount(any())).thenReturn(0L);

        AdminSystemDTOs.AdminAccountSaveRequest createReq = new AdminSystemDTOs.AdminAccountSaveRequest();
        createReq.setUsername("ops01");
        createReq.setRealName("运营一号");
        createReq.setPassword("plain123456");
        createReq.setRoleId(2L);
        systemService.saveAdmin(createReq);

        ArgumentCaptor<AdminUser> captor = ArgumentCaptor.forClass(AdminUser.class);
        verify(adminUserMapper).insert(captor.capture());
        assertTrue(encoder.matches("plain123456", captor.getValue().getPassword()));

        when(adminUserMapper.selectById(1L)).thenReturn(new AdminUser().setId(1L).setUsername("admin"));
        assertThrows(IllegalArgumentException.class, () -> systemService.deleteAdmin(1L));

        when(adminRoleMapper.selectById(1L)).thenReturn(new AdminRole().setId(1L).setCode("SUPER_ADMIN"));
        assertThrows(IllegalArgumentException.class, () -> systemService.deleteRole(1L));
    }

    @Test
    void statisticsOverviewAggregatesSalesExcludingCanceledOrdersAndReturns7DayTrend() {
        UserMapper userMapper = mock(UserMapper.class);
        ShopMapper shopMapper = mock(ShopMapper.class);
        ShopTypeMapper shopTypeMapper = mock(ShopTypeMapper.class);
        VoucherMapper voucherMapper = mock(VoucherMapper.class);
        VoucherOrderMapper orderMapper = mock(VoucherOrderMapper.class);
        UvStatisticsService uvService = mock(UvStatisticsService.class);

        when(userMapper.selectCount(null)).thenReturn(100L);
        when(userMapper.selectCount(any())).thenReturn(100L, 5L);
        when(shopMapper.selectCount(any())).thenReturn(14L, 2L);
        when(uvService.count(any(LocalDate.class))).thenReturn(88L);

        LocalDateTime now = LocalDateTime.now();
        VoucherOrder paid = new VoucherOrder().setId(1L).setVoucherId(10L).setStatus(2).setCreateTime(now);
        VoucherOrder canceled = new VoucherOrder().setId(2L).setVoucherId(10L).setStatus(4).setCreateTime(now);
        when(orderMapper.selectList(any())).thenReturn(List.of(paid, canceled));
        when(voucherMapper.selectByIds(anyCollection()))
                .thenReturn(List.of(new Voucher().setId(10L).setPayValue(4750L)));

        AdminStatisticsService stats = new AdminStatisticsService(
                userMapper, shopMapper, shopTypeMapper, voucherMapper, orderMapper, uvService);

        Map<String, Object> overview = stats.overview();
        assertEquals(2L, overview.get("orders"));
        assertEquals(47.5, overview.get("sales"));
        assertEquals(88L, overview.get("todayUv"));

        when(userMapper.selectList(any())).thenReturn(List.of());
        List<Map<String, Object>> trend = stats.userTrend(7);
        assertEquals(7, trend.size());
    }
}
