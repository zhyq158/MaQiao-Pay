-- Isolated verification database ONLY. Never run against production.
INSERT INTO fp_merchant (id, merchant_no, merchant_name, username, password, api_key, api_secret)
VALUES (7, 'M_CHECK', 'Isolated test merchant', 'qrcheck', MD5('QrCheckOnly20261127'), 'isolated-key', 'isolated-fixture-secret'),
       (99, 'M_FOREIGN', 'Isolated foreign merchant', 'qrforeign', MD5('QrCheckOnly20261127'), 'isolated-foreign-key', 'isolated-foreign-secret');
INSERT INTO fp_shop (id, merchant_id, shop_no, shop_name)
VALUES (12, 7, 'SHOP_CHECK', 'Isolated test shop'), (99, 99, 'FOREIGN_SHOP', 'Isolated foreign shop');
INSERT INTO fp_merchant_channel (id, merchant_id, channel_name, pay_type)
VALUES (1, 7, 'Test WeChat', 'wxpay'), (99, 99, 'Foreign WeChat', 'wxpay');
INSERT INTO fp_pay_qrcode (id, merchant_id, shop_id, channel_id, pay_type, qrcode_name, qrcode_url, sort_weight)
VALUES (1, 7, 12, '1', 'wxpay', 'Legacy normal code', 'wxp://isolated-legacy', -1);
