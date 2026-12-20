package zsj.bilibiliuser.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import zsj.bilibilicommon.exception.BusinessException;
import zsj.bilibilicommon.result.Result;
import zsj.bilibilicommon.result.ResultCode;
import zsj.bilibiliuser.mapper.UserMapper;
import zsj.bilibiliuser.pojo.dto.LoginDTO;
import zsj.bilibiliuser.pojo.dto.RegisterDTO;
import zsj.bilibiliuser.pojo.entity.UserEntity;
import zsj.bilibiliuser.pojo.vo.RegisterVO;
import zsj.bilibiliuser.pojo.vo.UserMeVO;
import zsj.bilibiliuser.pojo.vo.UserVO;
import zsj.bilibiliuser.service.UserService;

@Service
public class UserServiceImpl implements UserService {

    /**
     * 注册时赠送的初始硬币数。
     *
     * <p>投币功能依赖 {@code user.coin}，若不赠送则新用户永远无法投币
     * （会一直返回 30002 硬币余额不足）。</p>
     */
    private static final int INITIAL_COIN = 100;

    private final UserMapper userMapper;
    /**
     * 使用spring-security-crypto依赖。
     * 在由 framework 的 PasswordConfig 注册的 BCrypt 实现
     */
    private final PasswordEncoder encoder;

    public UserServiceImpl(UserMapper userMapper, PasswordEncoder encoder) {
        this.userMapper = userMapper;
        this.encoder = encoder;
    }


    /**
     *
     * @param login 登录参数（用户名 + 明文密码）
     * @return
     */
    @Override
    public Result<String> login(LoginDTO login) {
        //1.根据 username 获取对应用户（单表条件查询用 MP 内置方法，逻辑删除条件会自动追加）
        UserEntity user = userMapper.selectOne(
                new LambdaQueryWrapper<UserEntity>()
                        .eq(UserEntity::getUsername, login.getUsername()));

        //2.判断数据：用户不存在 和 密码错误 合并成同一个提示，防止用户名枚举
        if (user == null || !encoder.matches(login.getPassword(), user.getPassword())) {
            throw new BusinessException(ResultCode.PASSWORD_ERROR);
        }
        if (user.getStatus() == 0) {
            throw new BusinessException(ResultCode.ACCOUNT_BANNED);
        }

        //3.建立登录态
        StpUtil.login(user.getId());

        //4.返回 token
        return Result.ok(StpUtil.getTokenValue());
    }

    /**
     * 注册
     *
     * @param dto
     * @return
     */
    @Override
    public Result<RegisterVO> register(RegisterDTO dto) {

        // 1. 用户名唯一
        if (userMapper.exists(new LambdaQueryWrapper<UserEntity>()
                .eq(UserEntity::getUsername, dto.getUsername()))) {
            throw new BusinessException(ResultCode.USERNAME_EXISTS);//用户名已经被占用
        }

        // 2. 组装实体、加密密码、设默认值
        UserEntity user = new UserEntity();
        user.setUsername(dto.getUsername());//获取用户名
        user.setPassword(encoder.encode(dto.getPassword()));//加密密码
        user.setNickname(dto.getNickname());//昵称
        user.setGender(dto.getGender());//性别
        user.setLevel(0);//等级
        user.setCoin(INITIAL_COIN);//硬币：注册赠送，否则无法投币
        user.setStatus(1);//正常用户

        // 3. 唯一索引兜底：并发下两个请求都通过了第 1 步
        try {
            int userVo = userMapper.insert(user);
            StpUtil.login(user.getId());//生成token
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ResultCode.CONFLICT);
        }

        //4.组装返回给前端的数据
        RegisterVO registerVO = new RegisterVO();
        registerVO.setId(user.getId());
        registerVO.setUsername(user.getUsername());
        registerVO.setNickname(user.getNickname());
        registerVO.setToken(StpUtil.getTokenValue());

        //5.返回给前端参数
        return Result.ok(registerVO);
    }

    /**
     * 获取当前用户的信息（含硬币余额）
     *
     * @return UserMeVO:返回给前端的数据
     */
    @Override
    public Result<UserMeVO> getCurrentUser() {

        // 1. 获取当前用户的id
        long id = StpUtil.getLoginIdAsLong();

        // 2. 直接查库，当前用户需要额外返回 coin 等私有字段
        UserEntity user = userMapper.selectById(id);
        if (user == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }

        // 3. 组装 VO
        UserMeVO vo = new UserMeVO();
        vo.setId(user.getId());
        vo.setNickname(user.getNickname());
        vo.setAvatar(user.getAvatar());
        vo.setSignature(user.getSignature());
        vo.setGender(user.getGender());
        vo.setLevel(user.getLevel());
        vo.setCoin(user.getCoin());
        vo.setCreateTime(user.getCreateTime());

        return Result.ok(vo);
    }

    /**
     * 根据id查询用户
     *
     * @return
     */
    @Override
    public Result<UserVO> getIdByUser(Long id) {
        UserEntity user = userMapper.selectById(id);
        if (user == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }
        // 3. 组装 VO
        UserVO vo = new UserVO();
        vo.setId(user.getId());
        vo.setNickname(user.getNickname());
        vo.setAvatar(user.getAvatar());
        vo.setSignature(user.getSignature());
        vo.setGender(user.getGender());
        vo.setLevel(user.getLevel());
        vo.setCreateTime(user.getCreateTime());

        // 4. 返回前端
        return Result.ok(vo);
    }
}
