import { createClient } from "npm:@supabase/supabase-js@2";

const encoder = new TextEncoder();
const encode = (value: Uint8Array | string) => {
  const bytes = typeof value === "string" ? encoder.encode(value) : value;
  let binary = "";
  bytes.forEach((byte) => binary += String.fromCharCode(byte));
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
};

const pemBytes = (pem: string) => {
  const body = pem.replace(/-----BEGIN PRIVATE KEY-----|-----END PRIVATE KEY-----|\s/g, "");
  const binary = atob(body);
  return Uint8Array.from(binary, (character) => character.charCodeAt(0));
};

async function firebaseAccessToken(email: string, privateKey: string) {
  const now = Math.floor(Date.now() / 1000);
  const header = encode(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claim = encode(JSON.stringify({
    iss: email,
    scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token",
    iat: now,
    exp: now + 3600,
  }));
  const unsigned = `${header}.${claim}`;
  const key = await crypto.subtle.importKey("pkcs8", pemBytes(privateKey), { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
  const signature = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, encoder.encode(unsigned));
  const response = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: `${unsigned}.${encode(new Uint8Array(signature))}`,
    }),
  });
  if (!response.ok) throw new Error(`Firebase token request failed: ${await response.text()}`);
  return (await response.json()).access_token as string;
}

Deno.serve(async (request) => {
  if (request.method !== "POST") return new Response("Method not allowed", { status: 405 });
  const secret = Deno.env.get("TABLE_INVITATION_WEBHOOK_SECRET");
  if (!secret || request.headers.get("x-table-invitation-secret") !== secret) return new Response("Unauthorized", { status: 401 });

  try {
    const { record: invitation } = await request.json();
    if (!invitation || invitation.status !== "PENDING") return Response.json({ skipped: true });
    const secretKeys = JSON.parse(Deno.env.get("SUPABASE_SECRET_KEYS") ?? "{}");
    const serviceKey = secretKeys.default ?? Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
    const supabase = createClient(Deno.env.get("SUPABASE_URL")!, serviceKey!);
    const { data: devices, error } = await supabase.from("user_device_tokens").select("token").eq("user_id", invitation.invitee_id);
    if (error) throw error;
    const accessToken = await firebaseAccessToken(
      Deno.env.get("FIREBASE_CLIENT_EMAIL")!,
      Deno.env.get("FIREBASE_PRIVATE_KEY")!.replace(/\\n/g, "\n"),
    );
    const projectId = Deno.env.get("FIREBASE_PROJECT_ID")!;
    const sender = invitation.host_name || "A friend";
    const place = invitation.venue_name || "a venue";
    const table = invitation.table_label || "a table";
    for (const device of devices ?? []) {
      await fetch(`https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`, {
        method: "POST",
        headers: { Authorization: `Bearer ${accessToken}`, "Content-Type": "application/json" },
        body: JSON.stringify({ message: {
          token: device.token,
          notification: { title: "New table invitation", body: `${sender} invited you to join ${table} at ${place}.` },
          data: { invitation_id: invitation.id, table_session_id: invitation.table_session_id },
        } }),
      });
    }
    return Response.json({ sent: devices?.length ?? 0 });
  } catch (error) {
    return Response.json({ error: error instanceof Error ? error.message : "Notification failed" }, { status: 500 });
  }
});
