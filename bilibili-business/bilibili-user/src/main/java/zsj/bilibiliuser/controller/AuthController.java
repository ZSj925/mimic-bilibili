package zsj.bilibiliuser.controller;

import cn.dev33.satoken.stp.StpUtil;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import zsj.bilibilicommon.result.Result;
import zsj.bilibiliuser.pojo.dto.LoginDTO;
import zsj.bilibiliuser.pojo.dto.RegisterDTO;
import zsj.bilibiliuser.pojo.vo.RegisterVO;
import zsj.bilibiliuser.service.UserService;

/**
 * 登录 / 注册相关接口
 */
@Slf4j
@RestController
@RequestMapping("/auth")
public class AuthController {

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    /**
     * 登录：POST /auth/login
     *
     * @param login 请求体 JSON
     * @return data 为 token
     */
    @PostMapping("/login")
    public Result<String> login(@RequestBody @Valid LoginDTO login) {
        return userService.login(login);
    }

    /**
     * 注册：POST /auth/register
     *
     * @param reg 请求体 JSON，必须 @Valid 才会触发 DTO 上的校验注解
     * @return 新用户 id、昵称和 token
     */
    @PostMapping("/register")
    public Result<RegisterVO> register(@RequestBody @Valid RegisterDTO reg) {
        return userService.register(reg);
    }

    /**
     * 退出登录：POST /auth/logout
     */
    @PostMapping("/logout")
    public Result<Void> logout() {
        StpUtil.logout();
        return Result.ok();
    }

    /**
     * 查询登录状态：GET /auth/isLogin
     * 免登录可访问（已在拦截器里放行），未登录时返回 false 而不是 401
     */
    @GetMapping("/isLogin")
    public Result<Boolean> isLogin() {
        return Result.ok(StpUtil.isLogin());
    }
}
