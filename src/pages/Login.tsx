import { useState } from "react";
import { useAuth } from "../context/AuthContext";

/**
 * Appairage du téléphone (plus de compte ni de lien magique) : créer
 * l'espace, ou le rejoindre avec un code à 6 chiffres — code du/de la
 * partenaire, code « autre appareil » généré dans Réglages, ou code de
 * récupération donné après la migration.
 */
export default function Login() {
  const { createSpace, joinWithCode } = useAuth();
  const [mode, setMode] = useState<"choice" | "create" | "join">("choice");
  const [name, setName] = useState("Notre couple");
  const [code, setCode] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  async function run(action: () => Promise<{ error: string | null }>) {
    setLoading(true);
    setError(null);
    const { error } = await action();
    setLoading(false);
    if (error) setError(error);
  }

  return (
    <div className="center-screen">
      <div className="card" style={{ width: "100%", maxWidth: 400 }}>
        {mode === "choice" && (
          <div style={{ display: "flex", flexDirection: "column", gap: 12, textAlign: "center" }}>
            <div style={{ fontSize: 40, marginBottom: -4 }}>🪐</div>
            <h1 style={{ margin: 0 }}>Orbit</h1>
            <p style={{ color: "var(--md-sys-color-on-surface-variant)", marginTop: 0 }}>Le calendrier de votre couple.</p>
            <button className="btn btn-primary" onClick={() => setMode("join")}>
              J'ai un code
            </button>
            <button className="btn btn-secondary" onClick={() => setMode("create")}>
              Créer notre espace
            </button>
            <p style={{ color: "var(--md-sys-color-on-surface-variant)", fontSize: 13, margin: 0 }}>
              Déjà un espace ? Saisis le code à 6 chiffres affiché dans les Réglages de l'autre téléphone (ou ton code de
              récupération).
            </p>
          </div>
        )}

        {mode === "create" && (
          <div style={{ display: "flex", flexDirection: "column", gap: 12 }}>
            <h2 style={{ marginTop: 0 }}>Créer notre espace</h2>
            <p style={{ color: "var(--md-sys-color-on-surface-variant)", marginTop: -8, fontSize: 14 }}>
              Tu deviens titulaire de l'espace ; ton/ta partenaire le rejoindra ensuite avec un code généré dans tes
              Réglages.
            </p>
            <input className="input" value={name} onChange={(e) => setName(e.target.value)} placeholder="Nom (ex: Notre couple)" />
            {error && <p style={{ color: "var(--md-sys-color-error)", fontSize: 13, margin: 0 }}>{error}</p>}
            <button className="btn btn-primary" onClick={() => run(() => createSpace(name))} disabled={loading || !name.trim()}>
              {loading ? "Création..." : "Créer"}
            </button>
            <button className="btn btn-text" onClick={() => setMode("choice")}>
              Retour
            </button>
          </div>
        )}

        {mode === "join" && (
          <div style={{ display: "flex", flexDirection: "column", gap: 12 }}>
            <h2 style={{ marginTop: 0 }}>Rejoindre</h2>
            <p style={{ color: "var(--md-sys-color-on-surface-variant)", marginTop: -8 }}>
              Code à 6 chiffres (valable 10 minutes) généré dans les Réglages de l'autre téléphone, ou ton code de
              récupération.
            </p>
            <input
              className="input"
              value={code}
              onChange={(e) => setCode(e.target.value.replace(/\D/g, "").slice(0, 6))}
              placeholder="123456"
              inputMode="numeric"
              autoComplete="one-time-code"
              style={{ fontSize: 22, letterSpacing: 6, textAlign: "center" }}
            />
            {error && <p style={{ color: "var(--md-sys-color-error)", fontSize: 13, margin: 0 }}>{error}</p>}
            <button className="btn btn-primary" onClick={() => run(() => joinWithCode(code))} disabled={loading || code.length !== 6}>
              {loading ? "Connexion..." : "Rejoindre"}
            </button>
            <button className="btn btn-text" onClick={() => setMode("choice")}>
              Retour
            </button>
          </div>
        )}
      </div>
    </div>
  );
}
