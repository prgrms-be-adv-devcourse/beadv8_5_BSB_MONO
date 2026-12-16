-- 스토어 상품 문의 (CRC-42 M09). 문의 종류 STORE_PRODUCT만 상품 ID를 채우고 대회·주문은 비운다
alter table inquiry_inquiry add column product_id bigint;
