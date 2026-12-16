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
                '`' -> sb.append("\\u0060")
                '$' -> sb.append("\\u0024")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '<' -> sb.append("\\u003C")
                '>' -> sb.append("\\u003E")
                '\u2028' -> sb.append("\\u2028")
                '\u2029' -> sb.append("\\u2029")
                else -> if (ch.code < 0x20) {
                    sb.append("\\u%04X".format(ch.code))
                } else {
                    sb.append(ch)
                }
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

    /**
     * Injects a VIP target phone number into the focused input/textarea if one is active,
     * otherwise looks for a visible number/search input on the page (e.g., Vodafone pool search)
     * and dispatches Angular/React-safe input/change/Enter events.
     */
    fun buildInsertTargetNumberJs(phoneNumber: String): String {
        val escaped = escapeJsString(phoneNumber.trim())
        return """
            (function() {
              try {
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
                  el.focus();
                  el.dispatchEvent(new Event('input', { bubbles: true }));
                  el.dispatchEvent(new Event('change', { bubbles: true }));
                  el.dispatchEvent(new Event('keyup', { bubbles: true }));
                }

                var active = document.activeElement;
                if (active) {
                  var aTag = (active.tagName || '').toLowerCase();
                  if ((aTag === 'input' || aTag === 'textarea') && !active.disabled && !active.readOnly) {
                    setNativeValue(active, '$escaped');
                    return 'filled';
                  }
                }

                var inputs = document.querySelectorAll('input');
                var bestEl = null;
                var bestScore = -1;
                for (var i = 0; i < inputs.length; i++) {
                  var el = inputs[i];
                  if (el.disabled || el.readOnly) continue;
                  var t = (el.getAttribute('type') || 'text').toLowerCase();
                  if (t !== 'text' && t !== 'tel' && t !== 'search' && t !== 'number') continue;
                  var rect = el.getBoundingClientRect();
                  if (rect.width <= 0 || rect.height <= 0) continue;
                  var hint = [
                    el.getAttribute('name') || '',
                    el.getAttribute('id') || '',
                    el.getAttribute('placeholder') || '',
                    el.getAttribute('aria-label') || '',
                    el.className || ''
                  ].join(' ').toLowerCase();
                  if (hint.indexOf('email') !== -1 || hint.indexOf('national') !== -1) continue;
                  var score = 1;
                  if (hint.indexOf('search') !== -1 || hint.indexOf('بحث') !== -1) score += 5;
                  if (hint.indexOf('number') !== -1 || hint.indexOf('msisdn') !== -1 || hint.indexOf('رقم') !== -1) score += 4;
                  if (hint.indexOf('phone') !== -1 || hint.indexOf('mobile') !== -1 || hint.indexOf('موبايل') !== -1) score += 3;
                  if (el.closest && el.closest('vf-lines-pool, [class*="search"]')) score += 4;
                  if (score > bestScore) {
                    bestScore = score;
                    bestEl = el;
                  }
                }
                if (bestEl) {
                  setNativeValue(bestEl, '$escaped');
                  try {
                    bestEl.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', code: 'Enter', keyCode: 13, bubbles: true }));
                    bestEl.dispatchEvent(new KeyboardEvent('keyup', { key: 'Enter', code: 'Enter', keyCode: 13, bubbles: true }));
                  } catch (ke) {}
                  return 'filled';
                }
                return 'copied_only';
              } catch (e) {
                return 'copied_only';
              }
            })();
        """.trimIndent()
    }

    /**
     * Scans visible, enabled primary buttons/links for checkout progression actions
     * (التالي / تأكيد / حجز / متابعة / Continue / Next / Reserve / Confirm) while skipping
     * destructive or backward controls, clicks the best match, and returns "clicked:<label>" or "none".
     */
    fun buildClickNextCheckoutStepJs(): String {
        return """
            (function() {
              try {
                var nodes = document.querySelectorAll('button, input[type="submit"], input[type="button"], a[role="button"], [role="button"], a[class*="btn"], button[class*="btn"]');
                var bestEl = null;
                var bestScore = 0;
                var bestLabel = '';

                var highKeywords = [
                  'حجز الآن', 'احجز الآن', 'تأكيد ومتابعة',
                  'reserve now', 'book now', 'proceed to checkout'
                ];
                var mediumKeywords = [
                  'حجز', 'احجز', 'متابعة', 'استمرار', 'التالي', 'مواصلة',
                  'اختر الرقم', 'اختيار',
                  'checkout', 'reserve', 'continue', 'proceed', 'next', 'book', 'select'
                ];
                var blockedKeywords = [
                  'تأكيد الحجز', 'تأكيد الطلب', 'إتمام الحجز', 'إتمام الطلب', 'تأكيد',
                  'confirm order', 'confirm booking', 'complete order', 'place order', 'confirm', 'submit',
                  'إلغاء', 'رجوع', 'السابق', 'حذف', 'إغلاق', 'خروج', 'تعديل',
                  'cancel', 'back', 'previous', 'delete', 'remove', 'close', 'logout', 'sign out', 'reset'
                ];

                for (var i = 0; i < nodes.length; i++) {
                  var el = nodes[i];
                  if (!el || el.disabled || el.getAttribute('aria-disabled') === 'true') continue;
                  var rect = el.getBoundingClientRect();
                  if (rect.width < 20 || rect.height < 20) continue;
                  var cs = window.getComputedStyle(el);
                  if (cs && (cs.visibility === 'hidden' || cs.display === 'none' || cs.pointerEvents === 'none')) continue;

                  var rawLabel = (el.innerText || el.textContent || el.value || el.getAttribute('aria-label') || '').replace(/\s+/g, ' ').trim();
                  if (!rawLabel || rawLabel.length > 64) continue;
                  var lower = rawLabel.toLowerCase();

                  var blocked = false;
                  for (var b = 0; b < blockedKeywords.length; b++) {
                    if (lower.indexOf(blockedKeywords[b]) !== -1) {
                      blocked = true;
                      break;
                    }
                  }
                  if (blocked) continue;

                  var score = 0;
                  for (var h = 0; h < highKeywords.length; h++) {
                    if (lower.indexOf(highKeywords[h]) !== -1) {
                      score += 12;
                      break;
                    }
                  }
                  if (score === 0) {
                    for (var m = 0; m < mediumKeywords.length; m++) {
                      if (lower.indexOf(mediumKeywords[m]) !== -1) {
                        score += 6;
                        break;
                      }
                    }
                  }
                  if (score === 0) continue;

                  var cls = (el.className || '').toString().toLowerCase();
                  var typeAttr = (el.getAttribute('type') || '').toLowerCase();
                  if (typeAttr === 'submit') score += 3;
                  if (cls.indexOf('primary') !== -1 || cls.indexOf('cta') !== -1 || cls.indexOf('submit') !== -1 || cls.indexOf('next') !== -1) {
                    score += 2;
                  }
                  if (rect.top >= 0 && rect.bottom <= (window.innerHeight || 900)) {
                    score += 1;
                  }

                  if (score > bestScore) {
                    bestScore = score;
                    bestEl = el;
                    bestLabel = rawLabel;
                  }
                }

                if (bestEl) {
                  try { bestEl.scrollIntoView({ behavior: 'auto', block: 'center' }); } catch (se) {}
                  try { bestEl.focus(); } catch (fe) {}
                  bestEl.click();
                  return 'clicked:' + bestLabel.slice(0, 36);
                }
                return 'none';
              } catch (e) {
                return 'none';
              }
            })();
        """.trimIndent()
    }
}
