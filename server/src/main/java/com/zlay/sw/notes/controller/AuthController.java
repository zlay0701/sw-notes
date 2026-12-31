package com.zlay.sw.notes.controller;

import com.zlay.sw.notes.dto.AuthMeResponse;
import com.zlay.sw.notes.dto.LoginRequest;
import com.zlay.sw.notes.dto.RefreshRequest;
import com.zlay.sw.notes.dto.RegisterRequest;
import com.zlay.sw.notes.dto.SetPasswordRequest;
import com.zlay.sw.notes.dto.TokenPair;
import com.zlay.sw.notes.dto.WechatLoginRequest;
import com.zlay.sw.notes.security.CurrentUser;
import com.zlay.sw.notes.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 账号接口，对应规格书 6.2 的 /api/auth/*。 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    /**
     * 构造控制器。
     *
     * @param authService 账号服务
     */
    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /** 注册（受 ALLOW_REGISTER 开关与同 IP 每分钟 10 次限流约束）。 */
    @PostMapping("/register")
    public TokenPair register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request);
    }

    /** 用户名密码登录（受同 IP 每分钟 10 次限流约束）。 */
    @PostMapping("/login")
    public TokenPair login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    /** 微信小程序 code 换 openid 并自动建号（受限流约束）。 */
    @PostMapping("/wechat")
    public TokenPair wechat(@Valid @RequestBody WechatLoginRequest request) {
        return authService.wechatLogin(request);
    }

    /** 轮换 refresh token，旧 token 作废。 */
    @PostMapping("/refresh")
    public TokenPair refresh(@Valid @RequestBody RefreshRequest request) {
        return authService.refresh(request);
    }

    /** 登出并作废 refresh token；请求体需带 {refreshToken}。 */
    @PostMapping("/logout")
    public void logout(@Valid @RequestBody RefreshRequest request) {
        authService.logout(request);
    }

    /** 当前账号信息。 */
    @GetMapping("/me")
    public AuthMeResponse me() {
        return authService.me(CurrentUser.id());
    }

    /** 微信首登用户补设用户名与密码。 */
    @PostMapping("/set-password")
    public AuthMeResponse setPassword(@Valid @RequestBody SetPasswordRequest request) {
        return authService.setPassword(CurrentUser.id(), request);
    }
}
