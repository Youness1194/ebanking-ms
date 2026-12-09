#!/bin/bash
for db in customer_db account_db credit_db notification_db; do
  mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "CREATE DATABASE IF NOT EXISTS $db; GRANT ALL ON $db.* TO '$MYSQL_USER'@'%';"
done
