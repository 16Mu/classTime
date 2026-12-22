(() => {
    window.addEventListener("message", function connect(event) {
        if (event.data !== "classtime-shiguang" || event.ports.length !== 1) return;
        window.removeEventListener("message", connect);
        const port = event.ports[0];
        const pending = new Map();
        let nextId = 0;
        port.onmessage = ({ data }) => {
            const message = JSON.parse(data);
            const pair = pending.get(message.id);
            if (!pair) return;
            pending.delete(message.id);
            if (message.ok) pair.resolve(message.value);
            else pair.reject(new Error(message.value));
        };
        const call = (action, args) => new Promise((resolve, reject) => {
            const id = ++nextId;
            pending.set(id, { resolve, reject });
            port.postMessage(JSON.stringify({ id, action, args }));
        });
        const send = (action, args) => port.postMessage(JSON.stringify({ action, args }));
        const promise = {
            showAlert: (...args) => call("alert", args),
            showPrompt: (...args) => call("prompt", args),
            showSingleSelection: (...args) => call("select", args),
            saveImportedCourses: (...args) => call("courses", args),
            savePresetTimeSlots: (...args) => call("timeSlots", args),
            saveCourseConfig: (...args) => call("config", args),
            saveComboSchedule: (...args) => call("combo", args)
        };
        const standard = {
            showToast: (...args) => send("toast", args),
            notifyTaskCompletion: () => send("complete", [])
        };
        window.shiguangBridgePromise = window.AndroidBridgePromise = promise;
        window.shiguangBridge = window.AndroidBridge = standard;
        window.__classTimeShiguangValidate = (name, value) => {
            if (typeof window[name] !== 'function') return '找不到适配脚本的输入校验函数';
            const result = window[name](value);
            return result === false ? null : String(result || '输入无效');
        };
        send("ready", []);
    });
})();
