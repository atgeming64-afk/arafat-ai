'use strict';
// Live relay: client --WS--> Cloud Run --WS--> Gemini Live. Keys never leave the backend.
// A Gemini WebSocket CANNOT change its API key mid-session, so failover = close the old
// Gemini socket, open a NEW one with the next eligible key, same voice + system instruction,
// and tell the client with a control message. Conversation context is NOT magically restored:
// the client should re-send a short summary as its next message after a failover (the relay
// sends {type:'ayra_failover'} so the client can do that). If the client cannot do that,
// the new session starts fresh with the same persona — this is stated, not hidden.
const WebSocket = require('ws');
const { eligibleSlots } = require('./failover');
function attachLiveRelay(wss, deps) {
  wss.on('connection', async (clientWs, req) => {
    const ticket = new URL(req.url, 'http://localhost').searchParams.get('ticket');
    const session = deps.consumeTicket(ticket);
    if (!session) { clientWs.close(4401, 'Invalid or expired Live ticket'); return; }
    let geminiWs = null, currentSlot = null, closed = false;
    async function connectGemini(slots, firstSetup) {
      for (const slot of slots) {
        try {
          const key = await deps.getKey(slot.slot);
          const ws = new WebSocket(`wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=${encodeURIComponent(key)}`);
          await new Promise((resolve, reject) => { ws.once('open', resolve); ws.once('error', reject); });
          currentSlot = slot;
          ws.on('message', (data) => { if (!closed) { try { clientWs.send(data); } catch (_) {} } });
          ws.on('close', async (code, reason) => {
            if (closed) return;
            const reasonText = String(reason || code);
            const recoverable = /1011|429|503|1006|expired/i.test(reasonText) || code === 1011 || code === 1006;
            if (!recoverable) { try { clientWs.send(JSON.stringify({ type: 'ayra_error', message: `Live session ended (code ${code}). Tap Reconnect.` })); } catch (_) {} clientWs.close(1011, 'Gemini session ended'); return; }
            // Failover: mark + try next eligible key, then tell the client to re-send context.
            await deps.markFailure(slot, 'temporarily_unavailable', `Live closed (${code})`);
            const next = eligibleSlots(await deps.listSlots()).filter(s => s.slot !== slot.slot);
            if (next.length === 0) { try { clientWs.send(JSON.stringify({ type: 'ayra_error', message: 'Backup Live key unavailable. Tap Reconnect.' })); } catch (_) {} return; }
            try { clientWs.send(JSON.stringify({ type: 'ayra_failover', fromSlot: slot.slot, toSlot: next[0].slot, reason: reasonText })); } catch (_) {}
            geminiWs = await connectGemini(next, firstSetup).catch(() => null);
          });
          if (firstSetup) { try { ws.send(firstSetup); } catch (_) {} }
          geminiWs = ws; return ws;
        } catch (e) { await deps.markFailure(slot, 'temporarily_unavailable', e.message.slice(0, 200)); }
      }
      return null;
    }
    let firstSetup = null;
    clientWs.on('message', async (data) => {
      try {
        const parsed = JSON.parse(data.toString());
        if (parsed.setup) firstSetup = data.toString();
      } catch (_) { /* binary audio frames pass through unchanged */ }
      let wasSetup = false;
      try { const parsed2 = JSON.parse(data.toString()); if (parsed2.setup) wasSetup = true; } catch (_) {}
      if (!geminiWs) {
        const slots = eligibleSlots(await deps.listSlots());
        geminiWs = await connectGemini(slots, firstSetup);
        if (!geminiWs) { try { clientWs.send(JSON.stringify({ type: 'ayra_error', message: 'No healthy Live key available.' })); } catch (_) {} return; }
        if (wasSetup) return; // setup was already forwarded by connectGemini; do not send it twice
      }
      try { geminiWs.send(data); } catch (_) {}
    });
    clientWs.on('close', () => { closed = true; try { geminiWs && geminiWs.close(); } catch (_) {} });
  });
}
module.exports = { attachLiveRelay };
