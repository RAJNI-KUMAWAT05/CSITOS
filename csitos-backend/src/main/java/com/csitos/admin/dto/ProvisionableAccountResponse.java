package com.csitos.admin.dto;

import com.csitos.user.entity.User;

public record ProvisionableAccountResponse(Long userId, String fullName, String email) {
    public ProvisionableAccountResponse(User user) {
        this(user.getId(), user.getFullName(), user.getEmail());
    }
}
