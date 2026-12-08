package com.kongyun.tracememobackend.mapper;
import com.kongyun.tracememobackend.model.entity.User;
import com.kongyun.tracememobackend.model.req.user.UserQueryRequest;
import org.apache.ibatis.annotations.*;
import java.util.List;
@Mapper
public interface UserMapper {
 @Select("SELECT * FROM user WHERE id=#{id} AND isDelete=0")
 User findById(Long id);
 @Select("SELECT * FROM user WHERE userAccount=#{account} AND isDelete=0")
 User findByAccount(String account);
 @Select("SELECT COUNT(*) FROM user WHERE userAccount=#{account}")
 long countByAccount(String account);
 @Insert("INSERT INTO user(userAccount,userPassword,userName,userAvatar,userProfile,userRole) VALUES(#{userAccount},#{userPassword},#{userName},#{userAvatar},#{userProfile},#{userRole})")
 @Options(useGeneratedKeys=true,keyProperty="id")
 int insert(User user);
 @Update("<script>UPDATE user SET editTime=CURRENT_TIMESTAMP <if test='userName != null'>,userName=#{userName}</if><if test='userAvatar != null'>,userAvatar=#{userAvatar}</if><if test='userProfile != null'>,userProfile=#{userProfile}</if><if test='userRole != null'>,userRole=#{userRole}</if> WHERE id=#{id} AND isDelete=0</script>")
 int update(User user);
 @Update("UPDATE user SET isDelete=1 WHERE id=#{id} AND isDelete=0")
 int softDelete(Long id);
 long count(@Param("q") UserQueryRequest query);
 List<User> findPage(@Param("q") UserQueryRequest query,@Param("offset") long offset,@Param("limit") long limit);
}
