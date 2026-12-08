package com.kongyun.tracememobackend.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import com.kongyun.tracememobackend.constant.UserConstant;
import com.kongyun.tracememobackend.exception.BusinessException;
import com.kongyun.tracememobackend.exception.ErrorCode;
import com.kongyun.tracememobackend.exception.ThrowUtils;
import com.kongyun.tracememobackend.model.enums.UserRoleEnum;
import com.kongyun.tracememobackend.model.req.user.UserQueryRequest;
import com.kongyun.tracememobackend.model.vo.LoginUserVO;
import com.kongyun.tracememobackend.model.vo.UserVO;


import com.kongyun.tracememobackend.model.entity.User;
import com.kongyun.tracememobackend.mapper.UserMapper;
import com.kongyun.tracememobackend.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 用户 服务层实现。
 *
 * @author <a href="https://github.com/kongyun16">空云</a>
 */
@Service

public class UserServiceImpl implements UserService {
    private final UserMapper userMapper;
    public UserServiceImpl(UserMapper userMapper) { this.userMapper = userMapper; }


    /**
     * 获取用户列表
     * @param list
     * @return
     */
    @Override
    public List<UserVO> getUserVOList(List<User> list) {
        if(CollectionUtil.isEmpty(list)){
            return new ArrayList<>();
        }

        return list.stream().map(this::getUserVO).collect(Collectors.toList());
    }

    /**
     * 获取用户
     * @param user
     * @return
     */
    @Override
    public UserVO getUserVO(User user) {
        ThrowUtils.throwIf(user == null, ErrorCode.NOT_FOUND_ERROR);
        UserVO userVO = new UserVO();
        BeanUtil.copyProperties(user, userVO);
        return userVO;
    }

    /**
     *
     * 实现用户注销
     * @param request
     * @return
     */
    @Override
    public boolean userLogout(HttpServletRequest request) {
        //先判断用户是否登录
        Object userObj = request.getSession().getAttribute(UserConstant.USER_LOGIN_STATE);
        ThrowUtils.throwIf(userObj == null, ErrorCode.NOT_LOGIN_ERROR);
        request.getSession().invalidate();
        return true;
    }

    /**
     *
     * 获取当前已经登录的用户
     * @param request
     * @return
     */
    @Override
    public User getLoginUser(HttpServletRequest request) {
        Object userObj = request.getSession().getAttribute(UserConstant.USER_LOGIN_STATE);
        ThrowUtils.throwIf(userObj == null, ErrorCode.NOT_LOGIN_ERROR);
        //从数据库中返回对应的信息
        User user = (User) userObj;
        User currentUser = this.getById(user.getId());
        ThrowUtils.throwIf(currentUser == null, ErrorCode.NOT_LOGIN_ERROR);
        return currentUser;
    }

    /**
     * 用户登录
     * @param userAccount
     * @param userPassword
     * @param request
     * @return
     */
    @Override
    public LoginUserVO userLogin(String userAccount, String userPassword, HttpServletRequest request) {
        //1.参数校验
        if(StrUtil.hasBlank(userAccount, userPassword)){
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "参数为空");
        }
        if(userAccount.length() < 2 || userAccount.length() > 256){
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户账号过短");
        }
        if(userPassword.length() < 8){
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户密码不能少于8位");
        }

        //2.加密
        String encryptPassword = getEncryptPassword(userPassword);
        //3.查询用户是否存在
        User user = userMapper.findByAccount(userAccount);
        if (user != null && !encryptPassword.equals(user.getUserPassword())) { user = null; }
        if(user == null){
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户不存在或密码错误");
        }
        //4.如果用户存在，记录用户的登录态
        request.getSession();
        request.changeSessionId();
        request.getSession().setAttribute(UserConstant.USER_LOGIN_STATE, user);
        return  this.getLoginUserVO(user);
    }

    /**
     * 获取脱敏后的用户登录的数据
     * @param user
     * @return
     */
    @Override
    public LoginUserVO getLoginUserVO(User user) {
        if(user==null){
            return null;
        }
        LoginUserVO loginUserVO = new LoginUserVO();
        BeanUtil.copyProperties(user, loginUserVO);
        return loginUserVO;
    }

    @Override
    public long userRegister(String userAccount, String userPassword, String checkPassword) {
        //1.校验参数
        if(StrUtil.hasBlank(userAccount, userPassword, checkPassword)){
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "参数为空");
        }
        if(userAccount.length() < 2 || userAccount.length() > 256){
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户账号过短");
        }
        if(userPassword.length() < 8 || checkPassword.length() < 8){
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户密码不能少于8位");
        }
        if(!userPassword.equals(checkPassword)){
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "两次输入的密码不一致");
        }
        //2.查询用户是否已经存在
        long count = userMapper.countByAccount(userAccount);
        if(count > 0){
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户已存在");
        }
        //3.密码加密
        String encryptPassword = getEncryptPassword(userPassword);
        //4.创建用户，插入数据库

        User user = User.builder()
                .userAccount(userAccount)
                .userPassword(encryptPassword)
                .userName(userAccount)
                .userRole(UserRoleEnum.USER.getValue())
                .build();
        boolean saveResult = this.save(user);
        if(!saveResult){
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "注册失败，数据库错误");
        }
        return user.getId();
    }


    @Override
    public String getEncryptPassword(String userPassword) {
        // 盐值，混淆密码
        final String SALT = "KongYun";
        return DigestUtils.md5DigestAsHex((SALT + userPassword).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }





    @Override
    public User getById(Long id) { return id == null ? null : userMapper.findById(id); }

    @Override
    public boolean save(User user) {
        ThrowUtils.throwIf(user.getUserAccount() == null || user.getUserAccount().isBlank()
            || user.getUserAccount().length() < 2 || user.getUserAccount().length() > 256,
            ErrorCode.PARAMS_ERROR, "账号长度须为2至256个字符");
        if (user.getUserRole() == null) user.setUserRole(UserConstant.DEFAULT_ROLE);
        ThrowUtils.throwIf(UserRoleEnum.getEnumByValue(user.getUserRole()) == null,
            ErrorCode.PARAMS_ERROR, "用户角色无效");
        try { return userMapper.insert(user) == 1; }
        catch (org.springframework.dao.DuplicateKeyException exception) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户账号已存在");
        }
    }

    @Override
    public boolean updateById(User user) {
        ThrowUtils.throwIf(getById(user.getId()) == null, ErrorCode.NOT_FOUND_ERROR);
        return userMapper.update(user) == 1;
    }

    @Override
    public boolean removeById(Long id) {
        ThrowUtils.throwIf(id == null || id <= 0, ErrorCode.PARAMS_ERROR);
        return userMapper.softDelete(id) == 1;
    }

    @Override
    public com.kongyun.tracememobackend.common.Page<UserVO> listUserVOByPage(UserQueryRequest query) {
        long number = query.getPageNum();
        long size = query.getPageSize();
        ThrowUtils.throwIf(number < 1 || size < 1 || size > 100 || number > Integer.MAX_VALUE,
            ErrorCode.PARAMS_ERROR, "分页参数无效");
        String field = query.getSortField();
        java.util.Set<String> fields = java.util.Set.of("id","userAccount","userName","userRole","createTime","updateTime");
        ThrowUtils.throwIf(field != null && !field.isBlank() && !fields.contains(field),
            ErrorCode.PARAMS_ERROR, "排序字段无效");
        if (field == null || field.isBlank()) query.setSortField("createTime");
        ThrowUtils.throwIf(query.getSortOrder() != null && !java.util.Set.of("ascend","descend").contains(query.getSortOrder()),
            ErrorCode.PARAMS_ERROR, "排序方向无效");
        var page = new com.kongyun.tracememobackend.common.Page<UserVO>(number,size,userMapper.count(query));
        page.setRecords(getUserVOList(userMapper.findPage(query,(number-1)*size,size)));
        return page;
    }
}
