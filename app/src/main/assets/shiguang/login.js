(credentials => {
    // 教务页可能改写原型方法。直接遍历 DOM 集合，只向 WebView 返回状态字符串。
    if (document.readyState === 'loading' || !document.body) return 'loading';
    const visible = element => !!element && !element.disabled &&
        element.getClientRects().length > 0 && getComputedStyle(element).visibility !== 'hidden';
    const fields = document.querySelectorAll('input');
    let password = null;
    for (let i = 0; i < fields.length; i++) {
        const input = fields[i];
        if (!visible(input)) continue;
        if (!password && input.type === 'password') password = input;
        let description = `${input.name} ${input.id} ${input.autocomplete} ${input.placeholder}`;
        const labels = input.labels;
        for (let j = 0; labels && j < labels.length; j++) description += ' ' + labels[j].textContent;
        if (/captcha|verifycode|verification|one.?time|otp|验证码|动态码/i.test(description)) return 'challenge';
    }
    if (!password) return 'ready';
    if (!credentials) return 'login';
    if (location.origin !== credentials.origin) return 'untrusted';

    const form = password.form;
    if (form && new URL(form.action || location.href, location.href).origin !== credentials.origin) {
        return 'untrusted';
    }
    const scope = form || document;
    const inputs = scope.querySelectorAll('input');
    let username = null, candidate = null, count = 0;
    for (let i = 0; i < inputs.length; i++) {
        const input = inputs[i];
        if (!visible(input) || input.readOnly || !/^(text|email|tel|)$/.test(input.type)) continue;
        candidate = input;
        count++;
        if (/username|user.?name|account|student|学号|账号|用户名/i.test(
            `${input.autocomplete} ${input.name} ${input.id} ${input.placeholder}`)) {
            username = input;
            break;
        }
    }
    if (!username && count === 1) username = candidate;
    const buttons = scope.querySelectorAll('button, input[type="submit"], input[type="button"], [role="button"]');
    let submit = null;
    for (let i = 0; i < buttons.length; i++) {
        const button = buttons[i];
        if (!visible(button)) continue;
        if (/^(登\s*录|登\s*入|sign\s*in|log\s*in)$/i.test((button.textContent || button.value || '').trim())) {
            submit = button;
            break;
        }
        if (!submit && button.type === 'submit') submit = button;
    }
    if (!username || password.readOnly || (!submit && !form)) return 'unsupported';
    if (submit && submit.hasAttribute('formaction') &&
        new URL(submit.formAction, location.href).origin !== credentials.origin) {
        return 'untrusted';
    }

    const fill = (input, value) => {
        Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set.call(input, value);
        input.dispatchEvent(new Event('input', {bubbles: true}));
        input.dispatchEvent(new Event('change', {bubbles: true}));
    };
    fill(username, credentials.username);
    fill(password, credentials.password);
    if (submit) submit.click();
    else form.requestSubmit();
    return 'submitted';
})
