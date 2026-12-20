package zsj.bilibiliuser.pojo.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 用户实体，对应数据库 bilibili.user 表。
 */
@Data
@TableName("user")//指定对应的表名
public class UserEntity {

    /**
     * 用户ID；表中未设置 AUTO_INCREMENT，由 MyBatis-Plus 雪花算法生成
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 登录名/手机号，唯一索引 uk_username
     */

    private String username;

    /**
     * BCrypt 密文；加 @JsonIgnore 防止接口返回时把密码带出去
     */
    @JsonIgnore
    private String password;

    /**
     * 昵称
     */
    private String nickname;

    /**
     * 头像 URL
     */
    private String avatar;

    /**
     * 个性签名
     */
    private String signature;

    /**
     * 性别：0 保密，1 男，2 女
     */
    private Integer gender;

    /**
     * 生日，可为空
     */
    private LocalDate birthday;

    /**
     * 等级：0-6
     */
    private Integer level;

    /**
     * 硬币余额
     */
    private Integer coin;

    /**
     * 状态：0 封禁，1 正常
     */
    private Integer status;

    /**
     * 创建时间，由数据库默认值 CURRENT_TIMESTAMP(3) 填充
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /**
     * 更新时间，由数据库 ON UPDATE CURRENT_TIMESTAMP(3) 维护
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    /**
     * 逻辑删除标记：0 未删除，1 已删除；删除时会自动改写为 UPDATE ... SET deleted = 1
     */
    @TableLogic
    private Integer deleted;
}
