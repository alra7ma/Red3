package com.example.data.web

import com.example.model.CheckoutAutofillProfile

object TurboCheckoutJsHelper {

    fun escapeJsString(value: String): String {
        val sb = StringBuilder(value.length + 8)
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '\'' -> sb.append("\\'")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '<' -> sb.append("\\u003C")
                '>' -> sb.append("\\u003E")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Builds a framework-safe (Angular / React / Vanilla DOM) JS script that scans visible
     * enabled inputs/textareas and fills matching fields with saved user checkout data.
     * Returns JSON string: {"filledCount":N,"filledLabels":[...]}
     */
    fun buildSmartFormFillJs(profile: CheckoutAutofillProfile): String {
        val nameVal = escapeJsString(profile.fullName.trim())
        val nidVal = escapeJsString(profile.nationalId.trim())
        val phoneVal = escapeJsString(profile.phoneNumber.trim())
        val emailVal = escapeJsString(profile.email.trim())
        val notesVal = escapeJsString(profile.notes.trim())

        return """
            (function() {
              try {
                var data = {
                  fullName: '$nameVal',
                  nationalId: '$nidVal',
                  phoneNumber: '$phoneVal',
                  email: '$emailVal',
                  notes: '$notesVal'
                };

                function setNativeValue(el, val) {
                  var tag = (el.tagName || '').toLowerCase();
                  var proto = tag === 'textarea'
                    ? window.HTMLTextAreaElement && window.HTMLTextAreaElement.prototype
                    : window.HTMLInputElement && window.HTMLInputElement.prototype;
                  var desc = proto ? Object.getOwnPropertyDescriptor(proto, 'value') : null;
                  if (desc && desc.set) {
                    desc.set.call(el, val);
                  } else {
                    el.value = val;
                  }
                  el.dispatchEvent(new Event('input', { bubbles: true }));
                  el.dispatchEvent(new Event('change', { bubbles: true }));
                  el.dispatchEvent(new Event('blur', { bubbles: true }));
                }

                function collectHints(el) {
                  var parts = [
                    el.getAttribute('name') || '',
                    el.getAttribute('id') || '',
                    el.getAttribute('placeholder') || '',
                    el.getAttribute('aria-label') || '',
                    el.getAttribute('autocomplete') || '',
                    el.getAttribute('formcontrolname') || '',
                    el.getAttribute('type') || ''
                  ];
                  if (el.id) {
                    try {
                      var lbl = document.querySelector('label[for="' + el.id.replace(/"/g, '') + '"]');
                      if (lbl && lbl.innerText) parts.push(lbl.innerText);
                    } catch (e) {}
                  }
                  var parentLabel = el.closest ? el.closest('label, .form-group, .mat-form-field, vf-input') : null;
                  if (parentLabel && parentLabel.innerText) {
                    parts.push(parentLabel.innerText.slice(0, 80));
                  }
                  return parts.join(' ').toLowerCase();
                }

                function isVisible(el) {
                  if (!el || el.disabled || el.readOnly) return false;
                  var t = (el.getAttribute('type') || 'text').toLowerCase();
                  if (t === 'hidden' || t === 'submit' || t === 'button' || t === 'checkbox' || t === 'radio' || t === 'file' || t === 'password') return false;
                  var rect = el.getBoundingClientRect();
                  return rect.width > 0 && rect.height > 0;
                }

                var filledCount = 0;
                var filledLabels = [];
                var fields = document.querySelectorAll('input, textarea');

                for (var i = 0; i < fields.length; i++) {
                  var el = fields[i];
                  if (!isVisible(el)) continue;
                  var hint = collectHints(el);
                  var matchedKey = null;
                  var matchedLabel = '';

                  if (data.email && (hint.indexOf('email') !== -1 || hint.indexOf('mail') !== -1 || hint.indexOf('بريد') !== -1 || hint.indexOf('إيميل') !== -1)) {
                    matchedKey = 'email';
                    matchedLabel = 'البريد';
                  } else if (data.nationalId && (hint.indexOf('national') !== -1 || hint.indexOf('nid') !== -1 || hint.indexOf('ssn') !== -1 || hint.indexOf('identity') !== -1 || hint.indexOf('idnum') !== -1 || hint.indexOf('id_number') !== -1 || hint.indexOf('قومي') !== -1 || hint.indexOf('هوية') !== -1 || hint.indexOf('بطاقة') !== -1)) {
                    matchedKey = 'nationalId';
                    matchedLabel = 'الرقم القومي';
                  } else if (data.phoneNumber && (hint.indexOf('phone') !== -1 || hint.indexOf('mobile') !== -1 || hint.indexOf('msisdn') !== -1 || hint.indexOf('tel') !== -1 || hint.indexOf('contact') !== -1 || hint.indexOf('موبايل') !== -1 || hint.indexOf('هاتف') !== -1 || hint.indexOf('جوال') !== -1 || hint.indexOf('تليفون') !== -1)) {
                    matchedKey = 'phoneNumber';
                    matchedLabel = 'الهاتف';
                  } else if (data.fullName && (hint.indexOf('name') !== -1 || hint.indexOf('customer') !== -1 || hint.indexOf('client') !== -1 || hint.indexOf('الاسم') !== -1 || hint.indexOf('اسم') !== -1)) {
                    matchedKey = 'fullName';
                    matchedLabel = 'الاسم';
                  } else if (data.notes && (hint.indexOf('address') !== -1 || hint.indexOf('street') !== -1 || hint.indexOf('note') !== -1 || hint.indexOf('comment') !== -1 || hint.indexOf('عنوان') !== -1 || hint.indexOf('ملاحظ') !== -1)) {
                    matchedKey = 'notes';
                    matchedLabel = 'الملاحظات';
                  }

                  if (matchedKey && data[matchedKey]) {
                    setNativeValue(el, data[matchedKey]);
                    filledCount++;
                    if (filledLabels.indexOf(matchedLabel) === -1) {
                      filledLabels.push(matchedLabel);
                    }
                  }
                }
                return JSON.stringify({ filledCount: filledCount, filledLabels: filledLabels });
              } catch (err) {
                return JSON.stringify({ filledCount: 0, filledLabels: [], error: String(err) });
              }
            })();
        """.trimIndent()
    }

    /**
     * Injects a single value directly into the currently focused input/textarea inside the page.
     * Returns "true" if an editable active element received the value, otherwise "false".
     */
    fun buildInsertIntoActiveElementJs(value: String): String {
        val escaped = escapeJsString(value.trim())
        return """
            (function() {
              try {
                var el = document.activeElement;
                if (!el) return 'false';
                var tag = (el.tagName || '').toLowerCase();
                if (tag !== 'input' && tag !== 'textarea' && !el.isContentEditable) {
                  return 'false';
                }
                if (el.disabled || el.readOnly) return 'false';
                if (el.isContentEditable) {
                  el.innerText = '$escaped';
                  el.dispatchEvent(new Event('input', { bubbles: true }));
                  return 'true';
                }
                var proto = tag === 'textarea'
                  ? window.HTMLTextAreaElement && window.HTMLTextAreaElement.prototype
                  : window.HTMLInputElement && window.HTMLInputElement.prototype;
                var desc = proto ? Object.getOwnPropertyDescriptor(proto, 'value') : null;
                if (desc && desc.set) {
                  desc.set.call(el, '$escaped');
                } else {
                  el.value = '$escaped';
                }
                el.dispatchEvent(new Event('input', { bubbles: true }));
                el.dispatchEvent(new Event('change', { bubbles: true }));
                el.dispatchEvent(new Event('keyup', { bubbles: true }));
                return 'true';
              } catch (e) {
                return 'false';
              }
            })();
        """.trimIndent()
    }
}
