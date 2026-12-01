package zsj.bilibiliuser.service;

import zsj.bilibilicommon.result.Result;
import zsj.bilibiliuser.pojo.dto.LoginDTO;
import zsj.bilibiliuser.pojo.dto.RegisterDTO;
import zsj.bilibiliuser.pojo.vo.RegisterVO;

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
}
