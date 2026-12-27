create table products (id int primary key, name varchar(40));
create table orders (id int primary key, customer varchar(40));
create table items (order_id int, product_id int, quantity int);
