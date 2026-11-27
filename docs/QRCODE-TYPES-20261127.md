# 两类收款二维码

店铺的二维码管理分为「普通收款码（无金额）」与「固定金额收款码」两个独立页签，各有上传入口。商户独立二维码页也采用相同分类。原有码保留为普通码。

普通码扫码后需要手动输入订单金额；固定码必须先在微信或支付宝中实际生成带金额的收款码，再上传并填写码的真实金额。填写后台金额不会修改二维码内容，平台的不透明链接也无法可靠地离线证明其金额，使用前需扫码核对。

订单选码限制在同一商户、店铺、支付类型和启用状态内：优先选择金额完全相等的固定码；无匹配固定码时使用普通码；两者都没有则拒绝下单。绝不使用其他金额的固定码。原有权重及使用次数排序保留在每类候选中。

## 接口增量

商户 POST `/fastpay-server/api/merchant/qrcode`、管理员 POST `/fastpay-server/api/admin/qrcode` 的固定码示例：

```json
{
  "shopId": 12,
  "channelId": 1,
  "payType": "wxpay",
  "qrcodeName": "微信0.01元固定码",
  "qrcodeUrl": "从真实收款图片解析出的原始链接",
  "qrcodeType": "FIXED",
  "fixedAmount": "0.01"
}
```

普通码使用 `qrcodeType: "NORMAL"`，`fixedAmount: null`。旧客户端不传这两个字段仍按普通码处理。固定金额必须大于0、最多两位小数、最大99999999.99元。服务端校验店铺及通道归属。

分页接口增加可选 `qrcodeType=NORMAL|FIXED`，在数据库分页前过滤。响应中 `fixedAmount` 为 null 表示普通码，`qrcodeType` 由金额是否为空计算，避免两列状态不一致。订单支付页数据也返回这两个字段，分别提示手动输入或核对固定金额。

已有记录的类型和金额不可编辑；变更时另行上传，以免改变已有订单使用的码。原来的订单创建签名及通知签名协议不变，本次没有改变收款通知的订单核销规则。

## 数据迁移与验证

现有数据库只执行一次 `fastpay-server/src/main/resources/db/migration-fixed-qrcode.sql`。它只增加可空金额列及正数约束，旧行的金额保持 NULL。**不要在现有库执行 init.sql**，后者只用于全新数据库。

后端测试：`mvn -Dtest=PayQrcodeServiceTest test`。测试包括金额校验、同金额优先、普通码回退、分页分类、归属校验和金额不可变。

本地页面检查：先运行 `node deploy/qrcode-ui-check.mjs`，浏览器访问 `http://127.0.0.1:58006/fastpay-merchant/console/shop`，在该测试域设置 `merchant_token=local-fixture-only`。本地服务仅模拟接口，使用不可付款的测试二维码，不连接生产服务。可用 Playwright CLI 的 `run-code --filename deploy/qrcode-ui-merchant-check.js` 重复执行界面检查。

生产部署记录和环境专用脚本不属于通用功能文档，不在公开源码中提供。部署前应在自己的环境审查并执行数据库迁移；不要对已有数据库重新执行仅用于新库的 `init.sql`。测试通过不代表真实收款链路已在你的环境验证。
