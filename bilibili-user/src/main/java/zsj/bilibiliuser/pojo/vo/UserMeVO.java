package zsj.bilibiliuser.pojo.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 当前登录用户自己的资料。
 *
 * <p>与 {@link UserVO} 的区别：额外包含 {@code coin} 硬币余额等仅本人可见的字段。
 * 他人的主页仍然只返回 {@link UserVO}，不泄露余额。</p>
 */
@Data
public class UserMeVO {

    /**
     * 用户 ID，雪花 ID 超出 JS 安全整数范围，序列化为字符串
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    /** 昵称 */
    private String nickname;

    /** 头像 URL，未设置时为空串 */
    private String avatar;

    /** 个性签名，未设置时为空串 */
    private String signature;

    /** 性别：0 保密，1 男，2 女 */
    private Integer gender;

    /** 等级：0-6 */
    private Integer level;

    /** 硬币余额，投币前需要用它判断是否够用 */
    private Integer coin;

    /** 注册时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
}
