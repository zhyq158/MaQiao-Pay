-- 仅对已备份的 FastPay 数据库执行一次；旧码保持 NULL（普通码）。不要执行 init.sql。
ALTER TABLE fp_pay_qrcode
    ADD COLUMN fixed_amount DECIMAL(10,2) DEFAULT NULL COMMENT '固定金额；NULL为无金额普通码' AFTER qrcode_url,
    ADD CONSTRAINT chk_qrcode_fixed_amount CHECK (fixed_amount IS NULL OR fixed_amount > 0);
