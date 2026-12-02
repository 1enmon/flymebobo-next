package com.chenan.flymebobo;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * v956: 任务机器人换供血的自费决策腿（自探针
 * KeyVision v0.57 移植）：机器人每步的决策问用
 * 户自带 Key 的视觉模型，而不是借道识图。
 *
 * 凭据走模块现成 BYOK 配置——AgentSwapConfig 整
 * 包推送里的 base + key（即 Ai 卡「自带 Key」的
 * 接口与 Key，不新开第二套存储）；模型由调用方
 * 传入（RobotBrain 传 aiManualModel 口径的视觉
 * 模型名）。Key 只在内存里过、只进 Authorization
 * 头，永不落日志（最多记 keyLen，在供血推送行
 * 里）。
 *
 * 请求形状与探针同款：OpenAI 兼容 POST
 * {base}/chat/completions，system + user 文本 part
 * + 截图 image_url data: part，temperature 0.1；
 * 非流式先行，端点拒绝或无可解析内容时流式重试
 * 一次（拼 delta.content）。超时 connect 10s /
 * read 50s——taskagent 侧最多等 BRAIN_REPLY 80s，
 * 本腿失败后还要给借道重试留时间。
 *
 * 返回模型原始回复文本（RobotBrain 走同一套
 * validate），任何失败返回 null 并把原因写进日
 * 志（无 Key / HTTP 状态 / 超时 / 空内容）。本类
 * 不抛异常。
 */
public final class RobotKeyVision {

    private RobotKeyVision() {
    }

    static String ask(byte[] img, String sysPrompt,
            String userPrompt, String model, String tag) {
        if (model == null || model.trim().isEmpty()) {
            SwapLog.i(tag + " keyvision: no vision"
                    + " model configured (aiManualModel"
                    + " empty and no push yet) -> borrow"
                    + " fallback");
            return null;
        }
        AgentSwapConfig.Config cfg =
                AgentSwapConfig.load();
        if (cfg == null || cfg.key == null
                || cfg.key.trim().isEmpty()) {
            SwapLog.i(tag + " keyvision: no BYOK key"
                    + " available (via="
                    + (cfg == null ? "null" : cfg.via)
                    + ") -> borrow fallback");
            return null;
        }
        String base = cfg.base == null ? "" : cfg.base
                .trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        if (base.isEmpty()) {
            SwapLog.i(tag + " keyvision: BYOK base url"
                    + " empty -> borrow fallback");
            return null;
        }
        String url = base + "/chat/completions";
        String mime = sniffMime(img);
        String dataUrl = "data:" + mime + ";base64,"
                + Base64.encodeToString(img,
                        Base64.NO_WRAP);
        String content = post(url, cfg.key, model,
                sysPrompt, userPrompt, dataUrl, false,
                tag);
        if (content != null
                && !content.trim().isEmpty()) {
            return content;
        }
        SwapLog.i(tag + " keyvision: non-stream attempt"
                + " yielded nothing -> streaming retry");
        content = post(url, cfg.key, model, sysPrompt,
                userPrompt, dataUrl, true, tag);
        if (content == null
                || content.trim().isEmpty()) {
            SwapLog.i(tag + " keyvision: streaming"
                    + " attempt also empty -> borrow"
                    + " fallback");
            return null;
        }
        return content;
    }

    /** One POST attempt. stream=false expects a plain
     *  chat.completion JSON; stream=true reads SSE
     *  and concatenates choices[0].delta.content.
     *  Returns the assistant text or null (reason
     *  logged). */
    private static String post(String url, String key,
            String model, String sysPrompt,
            String userPrompt, String dataUrl,
            boolean stream, String tag) {
        HttpURLConnection conn = null;
        try {
            JSONObject textPart = new JSONObject();
            textPart.put("type", "text");
            textPart.put("text", userPrompt);
            JSONObject imgPart = new JSONObject();
            imgPart.put("type", "image_url");
            JSONObject imgUrl = new JSONObject();
            imgUrl.put("url", dataUrl);
            imgPart.put("image_url", imgUrl);
            JSONArray parts = new JSONArray();
            parts.put(textPart);
            parts.put(imgPart);
            JSONObject userMsg = new JSONObject();
            userMsg.put("role", "user");
            userMsg.put("content", parts);
            JSONArray messages = new JSONArray();
            if (sysPrompt != null
                    && !sysPrompt.isEmpty()) {
                JSONObject sysMsg = new JSONObject();
                sysMsg.put("role", "system");
                sysMsg.put("content", sysPrompt);
                messages.put(sysMsg);
            }
            messages.put(userMsg);
            JSONObject body = new JSONObject();
            body.put("model", model);
            body.put("temperature", 0.1);
            body.put("stream", stream);
            body.put("messages", messages);
            byte[] payload = body.toString().getBytes(
                    StandardCharsets.UTF_8);

            conn = (HttpURLConnection) new URL(url)
                    .openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(50000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type",
                    "application/json");
            conn.setRequestProperty("Authorization",
                    "Bearer " + key);
            conn.setFixedLengthStreamingMode(
                    payload.length);
            OutputStream out = conn.getOutputStream();
            out.write(payload);
            out.flush();
            out.close();
            int code = conn.getResponseCode();
            if (code != 200) {
                String err = readHead(conn
                        .getErrorStream(), 300);
                SwapLog.i(tag + " keyvision: HTTP " + code
                        + (stream ? " (stream)" : "")
                        + " body=" + err
                        + " -> attempt failed");
                return null;
            }
            if (!stream) {
                String text = readHead(conn
                        .getInputStream(), 1 << 20);
                if (text == null) {
                    SwapLog.i(tag + " keyvision: empty"
                            + " response body");
                    return null;
                }
                JSONObject o = new JSONObject(text);
                JSONArray choices = o.optJSONArray(
                        "choices");
                if (choices == null
                        || choices.length() == 0) {
                    SwapLog.i(tag + " keyvision: no"
                            + " choices in response: "
                            + head(text, 200));
                    return null;
                }
                JSONObject msg = choices
                        .getJSONObject(0)
                        .optJSONObject("message");
                String c = msg == null ? null : msg
                        .optString("content", null);
                if (c == null || c.trim().isEmpty()) {
                    SwapLog.i(tag + " keyvision: empty"
                            + " message content");
                    return null;
                }
                return c;
            }
            // Streaming: accumulate delta content.
            StringBuilder sb = new StringBuilder();
            BufferedReader rd = new BufferedReader(
                    new InputStreamReader(conn
                            .getInputStream(),
                            StandardCharsets.UTF_8));
            String line;
            while ((line = rd.readLine()) != null) {
                line = line.trim();
                if (!line.startsWith("data:")) {
                    continue;
                }
                String data = line.substring(5).trim();
                if ("[DONE]".equals(data)) {
                    break;
                }
                try {
                    JSONObject o = new JSONObject(data);
                    JSONArray choices = o.optJSONArray(
                            "choices");
                    if (choices == null
                            || choices.length() == 0) {
                        continue;
                    }
                    JSONObject first = choices
                            .getJSONObject(0);
                    JSONObject delta = first
                            .optJSONObject("delta");
                    if (delta != null) {
                        String c = delta.optString(
                                "content", "");
                        if (c != null) {
                            sb.append(c);
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            rd.close();
            if (sb.length() == 0) {
                SwapLog.i(tag + " keyvision: stream"
                        + " carried no content");
                return null;
            }
            return sb.toString();
        } catch (Throwable t) {
            SwapLog.i(tag + " keyvision: "
                    + (stream ? "stream " : "")
                    + "attempt exception: " + t);
            return null;
        } finally {
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** Step images are JPEG bytes under a .png name;
     *  label the data URL with the real format —
     *  strict vision endpoints reject a mislabelled
     *  payload. */
    private static String sniffMime(byte[] img) {
        if (img != null && img.length >= 3
                && (img[0] & 0xff) == 0xff
                && (img[1] & 0xff) == 0xd8
                && (img[2] & 0xff) == 0xff) {
            return "image/jpeg";
        }
        return "image/png";
    }

    private static String readHead(InputStream in,
            int cap) {
        if (in == null) {
            return null;
        }
        try {
            StringBuilder sb = new StringBuilder();
            byte[] buf = new byte[8192];
            int n;
            while (sb.length() < cap
                    && (n = in.read(buf)) > 0) {
                int take = Math.min(n, cap - sb
                        .length());
                sb.append(new String(buf, 0, take,
                        StandardCharsets.UTF_8));
            }
            in.close();
            return sb.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    private static String head(String s, int cap) {
        if (s == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder();
        int n = Math.min(s.length(), cap);
        for (int i = 0; i < n; i++) {
            char ch = s.charAt(i);
            sb.append(ch == '\n' || ch == '\r'
                    || ch < 0x20 ? ' ' : ch);
        }
        if (s.length() > cap) {
            sb.append("…");
        }
        return sb.toString();
    }
}
