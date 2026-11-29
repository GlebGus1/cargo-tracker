-- Выполняется ОДИН раз перед первым запуском backend.
-- Таблицы Hibernate создаст сам (spring.jpa.hibernate.ddl-auto=update),
-- но саму базу MySQL эта команда создать не может — URL жёстко указывает cargo_tracker_db.

CREATE DATABASE IF NOT EXISTS cargo_tracker_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;
