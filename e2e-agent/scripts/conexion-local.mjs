import { createServer } from "node:http";

// Sustituye solo el servicio de mensajes en una instancia aislada de la aplicación.
// No hay transporte saliente ni registro del cuerpo o de cabeceras.
export function servicioLocal() {
  return createServer(async (req, res) => {
    if (req.method !== "POST" || req.url.split("?")[0] !== "/v1/messages") {
      return res.writeHead(404).end();
    }
    try {
      let cuerpo = "";
      req.setEncoding("utf8");
      for await (const parte of req) {
        cuerpo += parte;
        if (cuerpo.length > 131072) return res.writeHead(413).end();
      }
      const { model, messages, stream } = JSON.parse(cuerpo);
      const contenido = messages?.[0]?.content;
      const texto = Array.isArray(contenido) && contenido.length === 1 ? contenido[0].text : contenido;
      if (stream || messages?.length !== 1 || messages[0].role !== "user" || typeof texto !== "string") {
        return res.writeHead(422).end();
      }
      let respuesta;
      if (texto.startsWith("Saluda al operador siguiendo la sección")) {
        respuesta = "Hola, soy Copiloto ROC, el agente de IA de Wellmart. ¿En qué puedo ayudarte?";
      } else if (texto.startsWith("Despídete del operador siguiendo la sección")) {
        respuesta = "Gracias por la conversación. La sesión del agente termina aquí.";
      } else {
        return res.writeHead(422).end();
      }
      res.writeHead(200, { "Content-Type": "application/json" }).end(JSON.stringify({
        id: "msg_local", type: "message", role: "assistant", model,
        content: [{ type: "text", text: respuesta }], stop_reason: "end_turn", stop_sequence: null,
        usage: { input_tokens: 0, output_tokens: 0 },
      }));
    } catch {
      res.writeHead(400).end();
    }
  });
}

if (import.meta.main) {
  servicioLocal().listen(18081, "127.0.0.1", () => console.log("Conexión local en el puerto 18081"));
}
