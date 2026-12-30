create table if not exists accounts(email varchar(180) primary key,display_name varchar(100),password_hash varchar(100),kind varchar(20));
create table if not exists farms(owner_id varchar(180) primary key,farm varchar(100),location varchar(100));
create table if not exists products(id varchar(36) primary key,owner_id varchar(180),title varchar(100),category varchar(30),price decimal(12,2),stock int check(stock>=0));
create table if not exists purchases(id varchar(36) primary key,buyer varchar(180),seller varchar(180),product varchar(36),title varchar(100),kg int,total decimal(16,2),address varchar(240),stage varchar(30),created timestamp default current_timestamp);
create table if not exists payments(purchase_id varchar(36) primary key,amount decimal(16,2),paid_at timestamp default current_timestamp);
create table if not exists events(id varchar(36) primary key,reference_id varchar(36),message varchar(180),sent boolean default false,created timestamp default current_timestamp);
create table if not exists notices(id varchar(36) primary key,reference_id varchar(36),message varchar(180),created timestamp default current_timestamp);
