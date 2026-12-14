// COLD DAY — landing interactiva (sin dependencias).
(function () {
  "use strict";

  // -------------------------------------------------------------------------
  // URL de la plataforma web (app Angular).
  // TODO(URL): reemplaza por el dominio público real de la app cuando se despliegue.
  // Todos los enlaces con [data-app] se completan a partir de esta base.
  // -------------------------------------------------------------------------
  var APP_URL = "https://app.coldday.com.co";
  var APP_ROUTES = {
    registro: "/registro",
    login: "/login",
    panel: "/panel"
  };

  var enlaces = document.querySelectorAll("[data-app]");
  Array.prototype.forEach.call(enlaces, function (el) {
    var ruta = APP_ROUTES[el.getAttribute("data-app")];
    if (ruta) {
      el.setAttribute("href", APP_URL.replace(/\/$/, "") + ruta);
    }
  });

  // Menú móvil
  var toggle = document.getElementById("navToggle");
  var links = document.getElementById("navLinks");
  if (toggle && links) {
    toggle.addEventListener("click", function () {
      var open = links.classList.toggle("open");
      toggle.setAttribute("aria-expanded", String(open));
    });
    links.addEventListener("click", function (e) {
      if (e.target.tagName === "A") {
        links.classList.remove("open");
        toggle.setAttribute("aria-expanded", "false");
      }
    });
  }

  // Año dinámico en el footer
  var year = document.getElementById("year");
  if (year) {
    year.textContent = String(new Date().getFullYear());
  }

  // Formulario B2B: valida campos + Habeas Data. Si LEAD_ENDPOINT está configurado,
  // envía JSON por fetch(); si no, abre WhatsApp con el resumen prellenado y ofrece
  // respaldo por correo para no depender de un cliente de correo local.
  var LEAD_ENDPOINT = "";
  var WHATSAPP_B2B = "573108492014";
  var form = document.getElementById("leadForm");
  var note = document.getElementById("formNote");
  var destino = "contacto@coldday.com.co";

  if (form) {
    form.addEventListener("submit", function (e) {
      e.preventDefault();

      var data = new FormData(form);
      var requeridos = ["empresa", "contacto", "correo", "telefono", "descripcion"];
      var faltante = requeridos.some(function (campo) {
        return !String(data.get(campo) || "").trim();
      });

      if (faltante) {
        note.textContent = "Completa todos los campos obligatorios (*).";
        note.className = "form__note err";
        return;
      }

      if (!data.get("habeasData")) {
        note.textContent = "Debes autorizar la Política de Tratamiento de Datos para continuar.";
        note.className = "form__note err";
        return;
      }

      var correo = String(data.get("correo") || "");
      if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(correo)) {
        note.textContent = "Ingresa un correo electrónico válido.";
        note.className = "form__note err";
        return;
      }

      var payload = {
        empresa: String(data.get("empresa") || "").trim(),
        contacto: String(data.get("contacto") || "").trim(),
        correo: correo.trim(),
        telefono: String(data.get("telefono") || "").trim(),
        categoriaServicio: String(data.get("categoriaServicio") || ""),
        descripcion: String(data.get("descripcion") || "").trim(),
        habeasDataAceptado: true
      };

      if (LEAD_ENDPOINT) {
        fetch(LEAD_ENDPOINT, {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify(payload)
        })
          .then(function (res) {
            if (!res.ok) throw new Error("HTTP " + res.status);
            note.textContent = "¡Solicitud recibida! Nuestro equipo te contactará pronto.";
            note.className = "form__note ok";
            form.reset();
          })
          .catch(function () {
            note.textContent = "No pudimos enviar la solicitud. Escríbenos por WhatsApp o a " + destino + ".";
            note.className = "form__note err";
          });
        return;
      }

      var cuerpo =
        "Hola COLD DAY, solicito cotización B2B:\n" +
        "Empresa: " + payload.empresa + "\n" +
        "Contacto: " + payload.contacto + "\n" +
        "Correo: " + payload.correo + "\n" +
        "Teléfono: " + payload.telefono + "\n" +
        "Línea: " + payload.categoriaServicio + "\n" +
        "Detalle: " + payload.descripcion;

      var waUrl = "https://wa.me/" + WHATSAPP_B2B + "?text=" + encodeURIComponent(cuerpo);
      window.open(waUrl, "_blank", "noopener,noreferrer");

      note.textContent = "¡Listo! Se abrió WhatsApp con tu solicitud. Si prefieres correo, escríbenos a " + destino + ".";
      note.className = "form__note ok";
      form.reset();
    });
  }
})();
