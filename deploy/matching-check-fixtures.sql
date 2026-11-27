-- Isolated database only. These intentionally ambiguous legacy rows must never be auto-confirmed.
INSERT INTO fp_shop (id, merchant_id, shop_no, shop_name)
VALUES (13,7,'SECOND_CHANNEL','Second channel'),(14,7,'SAME_CHANNEL','Same receiving channel');
INSERT INTO fp_merchant_channel (id, merchant_id, channel_name, pay_type)
VALUES (2,7,'Second independent receiver','wxpay');
INSERT INTO fp_pay_qrcode (id,merchant_id,shop_id,channel_id,pay_type,qrcode_name,qrcode_url,status,deleted)
VALUES (90,7,12,'1','wxpay','Deleted old QR','wxp://deleted-old',0,1),
       (91,7,13,'2','wxpay','Independent channel','wxp://channel-two',1,0),
       (92,7,14,'1','wxpay','Same channel other shop','wxp://same-channel',1,0);
INSERT INTO fp_pay_order (order_no,out_trade_no,merchant_id,shop_id,qrcode_id,pay_type,amount,subject,status,expire_time,create_time)
VALUES ('LEGACY_OLD','OLD',7,12,90,'wxpay',1.23,'legacy ambiguous',0,DATE_ADD(NOW(),INTERVAL 10 MINUTE),DATE_SUB(NOW(),INTERVAL 1 MINUTE)),
       ('LEGACY_NEW','NEW',7,12,90,'wxpay',1.23,'legacy ambiguous',0,DATE_ADD(NOW(),INTERVAL 10 MINUTE),DATE_SUB(NOW(),INTERVAL 1 MINUTE)),
       ('CLOSED_WINDOW','CLOSED',7,12,90,'wxpay',2.23,'closed window reservation',3,DATE_ADD(NOW(),INTERVAL 10 MINUTE),DATE_SUB(NOW(),INTERVAL 1 MINUTE));
