package zsj.bilibiliuser.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户相关接口
 */

@Slf4j
@RestController
@RequestMapping("users")
public class UserController {

    @GetMapping
    public void list(){
      log.info("成功运行");
    }

}
