package com.zlay.sw.notes.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zlay.sw.notes.config.AppProperties;
import com.zlay.sw.notes.domain.RefreshTokenEntity;
import com.zlay.sw.notes.domain.UserEntity;
import com.zlay.sw.notes.dto.AuthMeResponse;
import com.zlay.sw.notes.dto.LoginRequest;
import com.zlay.sw.notes.dto.RefreshRequest;
import com.zlay.sw.notes.dto.RegisterRequest;
import com.zlay.sw.notes.dto.SetPasswordRequest;
import com.zlay.sw.notes.dto.TokenPair;
import com.zlay.sw.notes.dto.WechatLoginRequest;
import com.zlay.sw.notes.exception.ApiException;
import com.zlay.sw.notes.repository.RefreshTokenRepository;
import com.zlay.sw.notes.repository.UserRepository;
import com.zlay.sw.notes.security.JwtService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * 账号服务：注册、登录、微信登录、refresh 轮换、登出与补设账号密码。
 * 安全约束：AppSecret 与 JWT_SECRET 仅从后端环境变量读取，绝不写入日志或返回前端；
 * refresh token 只以 SHA-256 摘要入库，轮换时立即作废旧记录。
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AppProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    /**
     * 构造账号服务。
     *
     * @param userRepository 用户仓库
     * @param refreshTokenRepository refresh 记录仓库
     * @param passwordEncoder BCrypt 密码编码器
     * @param jwtService JWT 服务
     * @param properties 应用配置
     * @param objectMapper JSON 解析器
     */
    public AuthService(UserRepository userRepository, RefreshTokenRepository refreshTokenRepository,
                       PasswordEncoder passwordEncoder, JwtService jwtService,
                       AppProperties properties, ObjectMapper objectMapper) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.properties = properties;
        this.objectMapper = objectMapper;
        // 微信 jscode2session 设置 5 秒连接与读取超时，避免网络异常拖住登录请求线程
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    /**
     * 用户名密码注册。
     *
     * @param request 用户名与密码
     * @return 令牌对
     */
    @Transactional
    public TokenPair register(RegisterRequest request) {
        if (!properties.allowRegister()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "当前未开放注册");
        }
        String username = request.username().trim();
        if (userRepository.existsByUsername(username)) {
            throw new ApiException(HttpStatus.CONFLICT, "USERNAME_TAKEN", "用户名已被占用");
        }
        UserEntity user = new UserEntity();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user = userRepository.save(user);
        return issueTokenPair(user.getId());
    }

    /**
     * 用户名密码登录。
     *
     * @param request 用户名与密码
     * @return 令牌对
     */
    @Transactional
    public TokenPair login(LoginRequest request) {
        UserEntity user = userRepository.findByUsername(request.username().trim())
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "用户名或密码错误"));
        if (user.getPasswordHash() == null
            || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "用户名或密码错误");
        }
        return issueTokenPair(user.getId());
    }

    /**
     * 微信小程序登录：用 code 在后端换 openid，新用户自动建号。
     *
     * @param request 小程序 uni.login 获取的 code
     * @return 令牌对
     */
    @Transactional
    public TokenPair wechatLogin(WechatLoginRequest request) {
        String appid = properties.wechat().appid();
        String secret = properties.wechat().secret();
        if (appid == null || appid.isBlank() || secret == null || secret.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "WECHAT_NOT_CONFIGURED", "微信登录尚未配置");
        }

        // AppSecret 只出现在内存中的请求 URL，绝不打印日志或返回前端
        String body = restClient.get()
            .uri(uri -> uri.scheme("https").host("api.weixin.qq.com").path("/sns/jscode2session")
                .queryParam("appid", appid)
                .queryParam("secret", secret)
                .queryParam("js_code", request.code())
                .queryParam("grant_type", "authorization_code")
                .build())
            .retrieve()
            .body(String.class);

        // 只在 try 中赋值一次，保证 effectively final，供下方 orElseGet lambda 捕获
        String openid;
        try {
            JsonNode json = objectMapper.readTree(body == null ? "{}" : body);
            if (json.hasNonNull("errcode") && json.get("errcode").asInt() != 0) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "WECHAT_LOGIN_FAILED", "微信登录失败，请重试");
            }
            openid = json.path("openid").asText("");
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "WECHAT_ERROR", "微信登录服务暂不可用");
        }
        if (openid.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "WECHAT_LOGIN_FAILED", "微信登录失败，请重试");
        }

        UserEntity user = userRepository.findByWechatOpenid(openid).orElseGet(() -> {
            UserEntity created = new UserEntity();
            created.setWechatOpenid(openid);
            return userRepository.save(created);
        });
        return issueTokenPair(user.getId());
    }

    /**
     * 用 refresh token 换取新令牌对，并作废旧 refresh token（轮换）。
     *
     * @param request 旧 refresh token
     * @return 新令牌对
     */
    @Transactional
    public TokenPair refresh(RefreshRequest request) {
        long userId = jwtService.parseUserId(request.refreshToken(), "refresh");
        RefreshTokenEntity record = refreshTokenRepository.findByTokenHash(sha256(request.refreshToken()))
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "登录已过期，请重新登录"));
        if (record.isRevoked() || !record.getUserId().equals(userId)
            || record.getExpiresAt().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "登录已过期，请重新登录");
        }
        record.setRevoked(true);
        refreshTokenRepository.save(record);
        return issueTokenPair(userId);
    }

    /**
     * 登出：作废指定 refresh token。
     *
     * @param request 当前 refresh token
     */
    @Transactional
    public void logout(RefreshRequest request) {
        long userId = jwtService.parseUserId(request.refreshToken(), "refresh");
        refreshTokenRepository.findByTokenHash(sha256(request.refreshToken()))
            .ifPresent(record -> {
                if (userId == record.getUserId()) {
                    record.setRevoked(true);
                    refreshTokenRepository.save(record);
                }
            });
    }

    /**
     * 查询当前登录账号信息。
     *
     * @param userId 当前用户 ID
     * @return 账号信息
     */
    @Transactional(readOnly = true)
    public AuthMeResponse me(long userId) {
        UserEntity user = requireUser(userId);
        return new AuthMeResponse(
            user.getId(),
            user.getUsername(),
            user.getWechatOpenid() != null && !user.getWechatOpenid().isBlank(),
            user.getPasswordHash() != null && !user.getPasswordHash().isBlank()
        );
    }

    /**
     * 微信首登用户补设用户名与密码，便于桌面/Web 用同一账号登录。
     *
     * @param userId 当前用户 ID
     * @param request 用户名与密码
     * @return 更新后的账号信息
     */
    @Transactional
    public AuthMeResponse setPassword(long userId, SetPasswordRequest request) {
        UserEntity user = requireUser(userId);
        if (user.getWechatOpenid() == null || user.getWechatOpenid().isBlank()
            || (user.getPasswordHash() != null && !user.getPasswordHash().isBlank())) {
            throw new ApiException(HttpStatus.CONFLICT, "PASSWORD_ALREADY_SET", "该账号已设置密码或不是微信账号");
        }
        String username = request.username().trim();
        if (userRepository.existsByUsername(username)) {
            throw new ApiException(HttpStatus.CONFLICT, "USERNAME_TAKEN", "用户名已被占用");
        }
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        userRepository.save(user);
        return me(userId);
    }

    /** 签发令牌对并持久化 refresh 摘要。 */
    private TokenPair issueTokenPair(long userId) {
        String jti = UUID.randomUUID().toString();
        String accessToken = jwtService.generateAccessToken(userId);
        String refreshToken = jwtService.generateRefreshToken(userId, jti);

        RefreshTokenEntity record = new RefreshTokenEntity();
        record.setId(UUID.randomUUID());
        record.setUserId(userId);
        record.setTokenHash(sha256(refreshToken));
        record.setExpiresAt(Instant.now().plusMillis(jwtService.getRefreshExpirationMs()));
        record.setRevoked(false);
        refreshTokenRepository.save(record);
        return new TokenPair(accessToken, refreshToken);
    }

    /** 按 ID 读取用户，不存在时返回 401（用户已被删除）。 */
    private UserEntity requireUser(long userId) {
        return userRepository.findById(userId)
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "账号不存在"));
    }

    /** 计算令牌 SHA-256 摘要（十六进制），数据库中不存明文令牌。 */
    private String sha256(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("计算摘要失败", ex);
        }
    }
}
