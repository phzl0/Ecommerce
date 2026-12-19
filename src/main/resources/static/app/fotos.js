import { useState } from "./vendor/react-bundle.js";
import { html, postForm } from "./common.js";

const MAX_SIDE = 1600;
export const photoUrl = id => `/api/account/photos/${id}`;

/** Reduz a foto no próprio aparelho: envia rápido no celular e já sai na posição certa. */
async function shrink(file) {
  const bitmap = await createImageBitmap(file);
  const scale = Math.min(1, MAX_SIDE / Math.max(bitmap.width, bitmap.height));
  const canvas = document.createElement("canvas");
  canvas.width = Math.round(bitmap.width * scale);
  canvas.height = Math.round(bitmap.height * scale);
  const context = canvas.getContext("2d");
  context.fillStyle = "#fff";
  context.fillRect(0, 0, canvas.width, canvas.height);
  context.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
  bitmap.close();
  return new Promise((resolve, reject) => canvas.toBlob(blob => blob ? resolve(blob) : reject(new Error()), "image/jpeg", 0.85));
}

export function PhotoPicker({ ids, onChange, max = 4, label = "Fotos (opcional)" }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  async function add(event) {
    const input = event.target;
    const files = [...input.files].slice(0, max - ids.length);
    setBusy(true);
    setError(input.files.length > files.length ? `São no máximo ${max} fotos.` : "");
    let next = ids;
    for (const file of files) {
      let photo;
      try { photo = await shrink(file); } catch { setError(`Não conseguimos abrir "${file.name}". Use uma foto JPG ou PNG.`); continue; }
      try {
        const form = new FormData();
        form.append("foto", photo, "foto.jpg");
        next = [...next, (await postForm("/api/account/photos", form)).id];
        onChange(next);
      } catch (failure) { setError(failure.code === "AUTH_REQUIRED" ? "Entre de novo na sua conta para enviar fotos." : failure.message); break; }
    }
    input.value = "";
    setBusy(false);
  }
  return html`<div className="lc-photo-picker">
    <span>${label}</span>
    ${ids.length ? html`<ul className="lc-photo-list">${ids.map((id, index) => html`<li key=${id}>
      <img src=${photoUrl(id)} alt=${`Foto ${index + 1}`} />
      <button type="button" aria-label=${`Remover foto ${index + 1}`} onClick=${() => onChange(ids.filter(item => item !== id))}>×</button></li>`)}</ul>` : null}
    ${ids.length < max ? html`<label className="lc-btn lc-btn-ghost lc-photo-add">${busy ? "Enviando…" : "Adicionar fotos"}
      <input type="file" accept="image/*" multiple disabled=${busy} onChange=${add} /></label>` : null}
    <small>Até ${max} fotos.</small>
    ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
  </div>`;
}

export function PhotoList({ ids, url = photoUrl, label = "Foto enviada" }) {
  return ids?.length ? html`<ul className="lc-photo-list">${ids.map((id, index) => html`<li key=${id}>
    <a href=${url(id)} target="_blank" rel="noopener" aria-label=${`${label} ${index + 1}: abrir em tamanho maior`}><img src=${url(id)} alt="" loading="lazy" /></a></li>`)}</ul>` : null;
}
