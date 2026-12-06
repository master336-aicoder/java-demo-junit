-- Loaded by @Sql("/sql/users.sql") inside a @DataJpaTest transaction.
-- The table is created by Hibernate (ddl-auto=create-drop); the row is rolled
-- back together with the test transaction, so tests stay isolated.
INSERT INTO app_user (id, name, email, age, created_at)
VALUES (9001, 'SqlUser', 'sql@example.com', 40, CURRENT_TIMESTAMP);
