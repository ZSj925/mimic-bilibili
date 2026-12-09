package zsj.bilibiliuser.service;

import zsj.bilibilicommon.result.Result;
import zsj.bilibiliuser.pojo.dto.LoginDTO;
import zsj.bilibiliuser.pojo.dto.RegisterDTO;
import zsj.bilibiliuser.pojo.vo.RegisterVO;
import zsj.bilibiliuser.pojo.vo.UserMeVO;
import zsj.bilibiliuser.pojo.vo.UserVO;

public interface UserService {

    /**
     * 登录：校验账号密码，成功后返回 Sa-Token 的 token
     *
     * @param login 登录参数（用户名 + 明文密码）
     * @return token 字符串
     */
    Result<String> login(LoginDTO login);

    /**
     * 注册
     *
     * @param reg
     * @return
     */
    Result<RegisterVO> register(RegisterDTO reg);

    /**
     * 获取当前用户的信息（含硬币余额等仅本人可见字段）
     *
     * @return
     */
    Result<UserMeVO> getCurrentUser();

    /**
     * 根据id查询用户
     * @return
     */
    Result<UserVO> getIdByUser(Long id);

}
