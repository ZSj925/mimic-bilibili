package zsj.bilibiliuser.pojo.vo;

import lombok.Data;

@Data
public class RegisterVO {
    private Long id;
    private String username;
    private String nickname;
    private String token;      // 前端存起来，后续放请求头 satoken
}