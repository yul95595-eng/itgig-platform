package com.itgig.dto;

import com.itgig.domain.enums.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** SPEC §6.2 认证相关 DTO。 */
public final class AuthDtos {

    private AuthDtos() {
    }

    /**
     * 注册请求体。roles 仅允许 CLIENT / DEVELOPER（ADMIN 不允许自注册，服务端强制校验）。
     */
    public record RegisterRequest(
            @NotBlank @Size(min = 3, max = 50) String username,
            @NotBlank @Email String email,
            @NotBlank @Size(min = 6, max = 64) String password,
            @Size(max = 50) String nickname,
            @NotNull List<Role> roles,
            @Size(max = 20) String phone,
            List<String> skills,
            @Size(max = 50) String city
    ) {
    }

    public record LoginRequest(
            @NotBlank String username,
            @NotBlank String password
    ) {
    }

    /** 登录/注册成功返回：{accessToken, tokenType, expiresIn, user:UserView} */
    public record AuthResult(String accessToken, String tokenType, long expiresIn, UserDtos.UserView user) {
    }
}
