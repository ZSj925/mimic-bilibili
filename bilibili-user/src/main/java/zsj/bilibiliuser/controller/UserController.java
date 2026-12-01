package zsj.bilibiliuser.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import zsj.bilibilicommon.result.Result;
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
     * @return
     */
    @GetMapping("me")
    public Result<UserVO> getCurrentUser() {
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
