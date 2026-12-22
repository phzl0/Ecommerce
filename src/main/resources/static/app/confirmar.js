/** Pergunta com a cara da loja, no lugar do confirm() do navegador. Também usada no admin. Devolve true ou false. */
export function confirmar({ title, text, confirm = "Confirmar", cancel = "Cancelar" }) {
  return new Promise(resolve => {
    const before = document.activeElement;
    const dialog = document.createElement("dialog");
    dialog.className = `lc-dialog${document.body.classList.contains("admin-body") ? "" : " lc-claro"}`;
    dialog.setAttribute("aria-labelledby", "lc-dialog-titulo");
    const add = (tag, textContent, className = "", parent = dialog) => {
      const node = parent.appendChild(document.createElement(tag));
      node.textContent = textContent;
      node.className = className;
      return node;
    };
    add("h2", title).id = "lc-dialog-titulo";
    if (text) {
      add("p", text).id = "lc-dialog-texto";
      dialog.setAttribute("aria-describedby", "lc-dialog-texto");
    }
    const actions = add("div", "", "lc-dialog-actions");
    const no = add("button", cancel, "lc-dialog-no", actions);
    const yes = add("button", confirm, "lc-dialog-yes", actions);
    no.type = yes.type = "button";
    no.onclick = () => dialog.close();
    yes.onclick = () => dialog.close("sim");
    dialog.onclick = event => { if (event.target === dialog) dialog.close(); };
    dialog.onclose = () => { dialog.remove(); before?.focus?.(); resolve(dialog.returnValue === "sim"); };
    document.body.append(dialog);
    dialog.showModal();
    yes.focus();
  });
}
