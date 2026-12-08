package com.kongyun.tracememobackend;

import com.kongyun.tracememobackend.mapper.UserMapper;
import com.kongyun.tracememobackend.service.impl.UserServiceImpl;
import com.kongyun.tracememobackend.model.entity.User;
import com.kongyun.tracememobackend.model.req.user.UserQueryRequest;
import com.kongyun.tracememobackend.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.dao.DuplicateKeyException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UserModuleTest {
    @Test
    void registrationReturnsGeneratedIdAndHandlesConcurrentDuplicate() {
        UserMapper mapper = mock(UserMapper.class);
        UserServiceImpl service = new UserServiceImpl(mapper);
        when(mapper.insert(any())).thenAnswer(call -> {
            User user = call.getArgument(0);
            assertEquals("user", user.getUserRole());
            assertNotEquals("password123", user.getUserPassword());
            user.setId(42L);
            return 1;
        });
        assertEquals(42L, service.userRegister("alice", "password123", "password123"));
        doThrow(new DuplicateKeyException("duplicate")).when(mapper).insert(any());
        assertThrows(BusinessException.class,
            () -> service.userRegister("alice", "password123", "password123"));
    }

    @Test
    void loginRefreshesUserAndRejectsDeletedSessionUser() {
        UserMapper mapper = mock(UserMapper.class);
        UserServiceImpl service = new UserServiceImpl(mapper);
        User user = User.builder().id(7L).userAccount("alice").userRole("user")
            .userPassword(service.getEncryptPassword("password123")).build();
        when(mapper.findByAccount("alice")).thenReturn(user);
        MockHttpServletRequest request = new MockHttpServletRequest();
        assertEquals(7L, service.userLogin("alice", "password123", request).getId());
        when(mapper.findById(7L)).thenReturn(null);
        assertThrows(BusinessException.class, () -> service.getLoginUser(request));
    }

    @Test
    void rejectsUnapprovedSortBeforeCallingDatabase() {
        UserMapper mapper = mock(UserMapper.class);
        UserQueryRequest query = new UserQueryRequest();
        query.setSortField("id; DROP TABLE user");
        assertThrows(BusinessException.class,
            () -> new UserServiceImpl(mapper).listUserVOByPage(query));
        verifyNoInteractions(mapper);
    }

    @Test
    void mapperXmlAndAnnotatedStatementsParse() throws Exception {
        org.apache.ibatis.session.Configuration configuration =
            new org.apache.ibatis.session.Configuration();
        try (var input = getClass().getResourceAsStream("/mapper/UserMapper.xml")) {
            assertNotNull(input);
            new org.apache.ibatis.builder.xml.XMLMapperBuilder(input, configuration,
                "mapper/UserMapper.xml", configuration.getSqlFragments()).parse();
        }
        assertTrue(configuration.hasStatement(UserMapper.class.getName() + ".findPage"));
        assertTrue(configuration.hasStatement(UserMapper.class.getName() + ".insert"));
    }
}
