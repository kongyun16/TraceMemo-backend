package com.kongyun.tracememobackend.mapper.typehandler;

import com.kongyun.tracememobackend.model.enums.ProjectStatusEnum;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class ProjectStatusTypeHandler extends BaseTypeHandler<ProjectStatusEnum> {
    @Override
    public void setNonNullParameter(PreparedStatement statement, int index, ProjectStatusEnum status,
                                    JdbcType jdbcType) throws SQLException {
        statement.setString(index, status.getValue());
    }

    @Override
    public ProjectStatusEnum getNullableResult(ResultSet result, String column) throws SQLException {
        return parse(result.getString(column));
    }

    @Override
    public ProjectStatusEnum getNullableResult(ResultSet result, int index) throws SQLException {
        return parse(result.getString(index));
    }

    @Override
    public ProjectStatusEnum getNullableResult(CallableStatement statement, int index) throws SQLException {
        return parse(statement.getString(index));
    }

    private ProjectStatusEnum parse(String value) {
        return value == null ? null : ProjectStatusEnum.fromValue(value);
    }
}
