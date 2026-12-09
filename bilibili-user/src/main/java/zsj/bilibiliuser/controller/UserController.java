package zsj.bilibiliuser.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import zsj.bilibilicommon.result.Result;
import zsj.bilibiliuser.pojo.vo.UserMeVO;
import zsj.bilibiliuser.pojo.vo.UserVO;
import zsj.bilibiliuser.service.UserService;

/**
 * 用户相关接口
 */

@Slf4j
@RestController
@RequestMapping("/users/")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }


    /**
     * 获取当前用户的信息
     *
     * @return 含硬币余额等仅本人可见字段
     */
    @GetMapping("me")
    public Result<UserMeVO> getCurrentUser() {
        return userService.getCurrentUser();
    }

    /**
     * 根据id查询用户
     *
     * @return
     */
    @GetMapping("{id}")
    public Result<UserVO> getIdByUser(@PathVariable Long id) {
        return userService.getIdByUser(id);
    }
}
