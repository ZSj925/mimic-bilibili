package zsj.bilibiliuser.pojo.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

@Data
public class RegisterVO {

    /**
     * 用户 ID。雪花 ID 超出 JS 安全整数范围（2^53-1），必须序列化成字符串，
     * 否则前端接收后末几位会变成 0，后续用该 ID 请求会查不到用户。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    private String username;

    private String nickname;

    private String token;      // 前端存起来，后续放请求头 satoken
}
