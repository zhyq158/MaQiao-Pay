"""Isolated FastPay only: exercises signed notifications without real money or production data."""
import concurrent.futures
import datetime
import hashlib
import hmac
import base64
import json
import time
import urllib.error
import urllib.parse
import urllib.request

BASE = "http://fastpay-matching-check-api:7001/fastpay-server/api"
SECRET = "isolated-fixture-secret"
checks = 0


def request(method, path, body=None, token=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    req = urllib.request.Request(BASE + path, data=None if body is None else json.dumps(body).encode(),
                                 headers=headers, method=method)
    try:
        response = urllib.request.urlopen(req, timeout=20)
    except urllib.error.HTTPError as error:
        response = error
    return json.load(response)


def check(condition, label):
    global checks
    assert condition, label
    checks += 1
    print("PASS:", label, flush=True)


for attempt in range(75):
    try:
        login = request("POST", "/merchant/login", {"username": "qrcheck", "password": "QrCheckOnly20261127"})
        if login["code"] == 200:
            break
    except (OSError, ValueError):
        pass
    time.sleep(1)
else:
    raise RuntimeError("Isolated API did not start")
token = login["data"]["token"]


def order(amount, shop="SHOP_CHECK", **options):
    fields = {"merchantNo": "M_CHECK", "outTradeNo": "MATCH_" + str(time.time_ns()),
              "shopNo": shop, "payType": "wxpay", "amount": amount,
              "subject": "isolated matching test", "timestamp": int(time.time()), **options}
    text = "&".join(key + "=" + str(fields[key]) for key in sorted(fields)) + "&key=" + SECRET
    fields["sign"] = hashlib.md5(text.encode()).hexdigest().upper()
    return request("POST", "/pay/create", fields)


def status(order_no):
    return request("GET", "/pay/status/" + order_no)["data"]["status"]


def notify(amount, channel=1, secret=SECRET, receive=None, invalid_sign=False):
    stamp = str(time.time_ns() // 1000000)
    signature = urllib.parse.quote(base64.b64encode(
        hmac.new(secret.encode(), (stamp + "\n" + secret).encode(), hashlib.sha256).digest()).decode(), safe="")
    if receive is None:
        receive = datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=8))).strftime("%Y-%m-%d %H:%M:%S")
    payload = {"channelId": channel, "packageName": "com.tencent.mm", "title": "微信支付",
               "msg": "微信支付 | 个人收款码到账¥" + amount, "receiveTime": receive,
               "timestamp": stamp, "sign": "invalid" if invalid_sign else signature}
    return request("POST", "/notify/callback", payload)


upload = request("POST", "/merchant/qrcode", {"shopId": 12, "channelId": 1, "qrcodeType": "FIXED",
    "fixedAmount": "1.00", "qrcodeUrl": "wxp://isolated-fixed-one", "qrcodeName": "one yuan"}, token)
check(upload["code"] == 200, "fixed one-yuan code uploaded")
first = order("1.00", returnUrl="https://merchant.invalid/paid")
check(first["code"] == 200, "first one-yuan order accepted")
first_no = first["data"]["orderNo"]
page = request("GET", "/pay/page/" + first_no)["data"]
check(page["qrcodeType"] == "FIXED" and float(page["amount"]) == 1, "exact fixed amount preserved")
check(page["returnUrl"] == "https://merchant.invalid/paid", "signed return URL retained for API orders")
check(order("1.00")["code"] == 409, "same-channel same-amount conflict rejected")
check(order("1.00", shop="SAME_CHANNEL")["code"] == 409, "same receiver conflicts across shops")
second = order("1.00", shop="SECOND_CHANNEL")
check(second["code"] == 200, "independent channel can accept same amount")
second_no = second["data"]["orderNo"]
check(order("2.23")["code"] == 409, "closed order reserves its unexpired payment window even on deleted QR")

check(notify("1.23")["message"] == "已接收", "legacy ambiguity requires manual reconciliation")
check(status("LEGACY_OLD") == 0 and status("LEGACY_NEW") == 0, "neither legacy candidate was auto-paid")
check(notify("1.00", invalid_sign=True)["code"] != 200, "invalid signature rejected")
check(status(first_no) == 0, "rejected callback leaves payment unpaid")
check(notify("1.00", channel=99, secret="isolated-foreign-secret")["message"] == "已接收",
      "foreign merchant channel cannot claim this payment")
check(status(first_no) == 0 and status(second_no) == 0, "merchant boundary preserved")
check(notify("1.00", receive="invalid")["message"] == "已接收", "invalid notification time never guesses")
time.sleep(1.1)
check(notify("1.00")["message"] == "处理成功", "signed unique receipt confirms intended order")
check(status(first_no) == 1 and status(second_no) == 0, "notification does not cross channel boundary")
check(notify("1.00")["message"] == "已接收", "duplicate callback does not claim another channel")
check(status(second_no) == 0, "other receiver remains unpaid")
time.sleep(1.1)
check(notify("1.00", channel=2)["message"] == "处理成功", "second channel confirms only its own order")

normal = request("POST", "/merchant/qrcode", {"shopId": 12, "channelId": 1,
    "qrcodeUrl": "wxp://isolated-normal", "qrcodeName": "normal"}, token)
check(normal["code"] == 200, "normal QR available for concurrency checks")
with concurrent.futures.ThreadPoolExecutor(max_workers=6) as pool:
    results = list(pool.map(lambda _: order("3.00"), range(6)))
check(sum(result["code"] == 200 for result in results) == 1, "six concurrent requests allocate exactly one order")
check(sum(result["code"] == 409 for result in results) == 5, "all concurrent conflicts return explicit 409")
active = next(result["data"]["orderNo"] for result in results if result["code"] == 200)
check(request("POST", "/merchant/order/" + active + "/close", token=token)["code"] == 200,
      "owner can explicitly close unpaid order")
check(order("3.00")["code"] == 409, "closing does not immediately reuse a still-payable screenshot window")
check(status(first_no) == 1, "paid order preserved throughout checks")
print("MATCHING INTEGRATION PASSED:", checks, "checks; isolated containers only", flush=True)
