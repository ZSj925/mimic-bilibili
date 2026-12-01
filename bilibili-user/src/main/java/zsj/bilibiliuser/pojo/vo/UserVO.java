package zsj.bilibiliuser.pojo.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 他人主页、视频作者卡片、评论/弹幕发送者等场景对外暴露的用户信息。
 *
 * <p>只包含公开字段，不包含 username、birthday、coin、status、deleted。</p>
 */
@Data
public class UserVO {

    /**
     * 用户 ID。
     * 雪花 ID 超出 JS 安全整数范围（2^53-1），必须序列化成字符串。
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

    /** 注册时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
}