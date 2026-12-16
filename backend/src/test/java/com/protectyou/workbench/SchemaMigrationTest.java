package com.protectyou.workbench;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class SchemaMigrationTest {

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void createsEveryTableInTheDesign() {
		List<String> tables = jdbc.queryForList("""
				select table_name from information_schema.tables
				where table_schema = 'public' and table_type = 'BASE TABLE'""", String.class);

		assertThat(tables).contains("adjuster", "repairer", "policy", "claim", "repair_estimate",
				"assessment", "payment", "status_history", "document", "repairer_message");
	}

	@Test
	void storesEveryAmountAsAnExactDecimalWithTwoPlaces() {
		List<Map<String, Object>> amountColumns = jdbc.queryForList("""
				select table_name, column_name, data_type, numeric_precision, numeric_scale
				from information_schema.columns
				where table_schema = 'public' and column_name like '%amount'""");

		assertThat(amountColumns).hasSizeGreaterThanOrEqualTo(8);
		assertThat(amountColumns).allSatisfy(column -> {
			assertThat(column.get("data_type")).as(column.toString()).isEqualTo("numeric");
			assertThat(column.get("numeric_precision")).as(column.toString()).isEqualTo(14);
			assertThat(column.get("numeric_scale")).as(column.toString()).isEqualTo(2);
		});
	}
}
