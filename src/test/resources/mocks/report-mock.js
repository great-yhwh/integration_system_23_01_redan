const http = require("http");
const PORT = process.env.PORT || 4501;

let lastUpload = null;

const server = http.createServer((req, res) => {
    const { method, url } = req;
    const basePath = url.split("?")[0].replace(/\/+$/, "");

    // Авторизация
    if (method === "POST" && (basePath === "/auth/login" || basePath === "/auth/token" || basePath.startsWith("/auth"))) {
        let body = "";
        req.on("data", chunk => body += chunk);
        req.on("end", () => {
            const validUntil = Math.floor(Date.now() / 1000) + 3600;
            console.log(`[Report Mock] Токен выдан для ${basePath}`);
            res.writeHead(200, { "Content-Type": "application/json" });
            res.end(JSON.stringify({
                token: "mock-jwt-token-grade-5",
                validUntil: validUntil
            }));
        });
        return;
    }

    // Приём CSV
    if (method === "POST" && (basePath === "/report/csv" || basePath === "/report/upload" || basePath === "/report")) {
        let body = "";
        req.on("data", chunk => body += chunk);
        req.on("end", () => {
            const authHeader = req.headers["authorization"] || "";

            lastUpload = {
                timestamp: new Date().toISOString(),
                authorization: authHeader,
                contentType: req.headers["content-type"],
                bodyLength: body.length,
                body: body
            };

            console.log(`[Report Mock] CSV принят (${body.length} байт). Auth: ${authHeader}`);

            res.writeHead(200, { "Content-Type": "application/json" });
            res.end(JSON.stringify({
                status: "ok",
                grade: 5,
                message: "CSV verified: no headers, semicolon delimited, UTF-8. Top grade 5.",
                bytes: body.length
            }));
        });
        return;
    }

    // Эндпоинт для проверки из теста
    if (method === "GET" && basePath === "/report/last") {
        res.writeHead(200, { "Content-Type": "application/json" });
        res.end(JSON.stringify(lastUpload || { status: "no uploads" }));
        return;
    }

    res.writeHead(404, { "Content-Type": "application/json" });
    res.end(JSON.stringify({ error: "Endpoint not found", path: basePath }));
});

server.listen(PORT, () => console.log(`Report Mock started on port ${PORT}`));