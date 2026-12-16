create table order_store_cart_item (
	id bigint not null auto_increment,
	member_id bigint not null,
	product_id bigint not null,
	option_id bigint,
	quantity integer not null,
	create_date datetime(6),
	modify_date datetime(6),
	primary key (id),
	index idx_store_cart_item_member (member_id, id)
);
