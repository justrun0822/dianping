package com.hmdp;

import com.hmdp.dto.UserDTO;
import com.hmdp.utils.UserHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class UserHolderTest {

    @AfterEach
    void tearDown() {
        UserHolder.removeUser();
    }

    @Test
    void removesUserFromCurrentThread() {
        UserDTO user = new UserDTO();
        user.setId(42L);
        UserHolder.saveUser(user);

        assertEquals(42L, UserHolder.getUser().getId());
        UserHolder.removeUser();
        assertNull(UserHolder.getUser());
    }
}
