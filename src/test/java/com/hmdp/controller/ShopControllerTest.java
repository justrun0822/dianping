package com.hmdp.controller;

import com.hmdp.config.WebExceptionAdvice;
import com.hmdp.dto.Result;
import com.hmdp.dto.ShopRequest;
import com.hmdp.entity.Shop;
import com.hmdp.service.IShopService;
import com.hmdp.service.ShopGeoIndexService;
import com.hmdp.utils.RedisBloomFilter;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.format.DateTimeParseException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ShopControllerTest {

    @Test
    void saveShopPopulatesNonNullDefaultsForStrictMysqlColumns() {
        IShopService shopService = mock(IShopService.class);
        RedisBloomFilter bloomFilter = mock(RedisBloomFilter.class);
        ShopGeoIndexService geoIndexService = mock(ShopGeoIndexService.class);
        doAnswer(invocation -> {
            Shop shop = invocation.getArgument(0);
            shop.setId(55L);
            return true;
        }).when(shopService).save(any(Shop.class));

        ShopController controller = new ShopController(shopService, bloomFilter, geoIndexService);
        ShopRequest request = new ShopRequest();
        request.setName("新测试商户");
        request.setTypeId(1L);
        request.setAddress("杭州市拱墅区测试路1号");
        request.setX(120.15);
        request.setY(30.31);

        Result result = controller.saveShop(request);

        assertTrue(Boolean.TRUE.equals(result.getSuccess()));
        assertEquals(55L, result.getData());
        ArgumentCaptor<Shop> captor = ArgumentCaptor.forClass(Shop.class);
        verify(shopService).save(captor.capture());
        Shop saved = captor.getValue();
        assertEquals("", saved.getImages());
        assertEquals(0, saved.getSold());
        assertEquals(0, saved.getComments());
        assertEquals(0, saved.getScore());
        verify(bloomFilter).addShop(55L);
        verify(geoIndexService).add(saved);
    }

    @Test
    void dateTimeParseExceptionMapsToBadRequest() {
        WebExceptionAdvice advice = new WebExceptionAdvice();
        ResponseEntity<Result> response = advice.handleDateTimeParse(
                new DateTimeParseException("invalid", "not-a-date", 0));

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("INVALID_ARGUMENT", response.getBody().getErrorCode());
    }
}
