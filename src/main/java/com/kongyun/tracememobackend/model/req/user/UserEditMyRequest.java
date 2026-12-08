package com.kongyun.tracememobackend.model.req.user;
import lombok.Data;
import java.io.Serializable;
/** 当前用户可修改的个人资料，身份由会话确定。 */
@Data
public class UserEditMyRequest implements Serializable {
    private String userName;
    private String userAvatar;
    private String userProfile;
    private static final long serialVersionUID = 1L;
}
