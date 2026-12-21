package io.onedev.server.persistence;

import java.sql.Types;

import org.hibernate.dialect.PostgreSQL82Dialect;
import org.hibernate.type.descriptor.sql.BinaryTypeDescriptor;
import org.hibernate.type.descriptor.sql.LongVarcharTypeDescriptor;
import org.hibernate.type.descriptor.sql.SqlTypeDescriptor;

/**
 * Map blob to bytea and clob to text to avoid below issues:
 * <ul>
 * <li> Blobs are stored in a separate table and will not be removed automatically even 
 * if the associating row is removed
 * <li> It cannot load blobs/clobs in auto-commit mode, meaning that we cannot lazy load 
 * entities with blob/clob fields out side of a transaction even if Hibernate session 
 * is available 
 */
public class PostgreSQLDialect extends PostgreSQL82Dialect {

	public PostgreSQLDialect() {
		super();
		registerColumnType(Types.BLOB, "bytea");
	}

	@Override
	public SqlTypeDescriptor remapSqlTypeDescriptor(SqlTypeDescriptor sqlTypeDescriptor) {
		if (sqlTypeDescriptor.getSqlType() == java.sql.Types.BLOB) {
			return BinaryTypeDescriptor.INSTANCE;
		} else if (sqlTypeDescriptor.getSqlType() == java.sql.Types.CLOB) {
			return LongVarcharTypeDescriptor.INSTANCE;
		}
		return super.remapSqlTypeDescriptor(sqlTypeDescriptor);
	}

}
