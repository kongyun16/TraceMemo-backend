package com.kongyun.tracememobackend.service;
import com.kongyun.tracememobackend.common.Page;
import com.kongyun.tracememobackend.model.entity.User;
import com.kongyun.tracememobackend.model.req.user.UserQueryRequest;
import com.kongyun.tracememobackend.model.vo.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
public interface UserService {
 long userRegister(String account,String password,String confirmation);
 LoginUserVO userLogin(String account,String password,HttpServletRequest request);
 boolean userLogout(HttpServletRequest request);
 User getLoginUser(HttpServletRequest request);
 LoginUserVO getLoginUserVO(User user);
 UserVO getUserVO(User user);
 List<UserVO> getUserVOList(List<User> users);
 String getEncryptPassword(String password);
 User getById(Long id);
 boolean save(User user);
 boolean updateById(User user);
 boolean removeById(Long id);
 Page<UserVO> listUserVOByPage(UserQueryRequest query);
}
