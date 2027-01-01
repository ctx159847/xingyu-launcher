package com.bai.handheldreplica;

/**
 * Shizuku 用户服务：Shizuku 会把这个类加载到一个以 shell 身份运行的进程里，
 * 所以这里 Runtime.exec 出来的命令就是 shell 权限，不需要 root。
 * 只做一件事——跑一条命令、把输出带回去。
 */
public class UserShellService extends IUserShell.Stub {

    public UserShellService() {
    }

    /** Shizuku 在销毁用户服务时会调这个，留着空实现就行 */
    public void destroy() {
    }

    @Override
    public String run(String cmd) {
        if (cmd == null || cmd.length() == 0) return "";
        StringBuilder sb = new StringBuilder();
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"sh", "-c", cmd});
            java.io.BufferedReader out = new java.io.BufferedReader(
                    new java.io.InputStreamReader(p.getInputStream()));
            java.io.BufferedReader err = new java.io.BufferedReader(
                    new java.io.InputStreamReader(p.getErrorStream()));
            String line;
            while ((line = out.readLine()) != null) sb.append(line).append('\n');
            String e;
            while ((e = err.readLine()) != null) {
                if (sb.length() == 0) sb.append(e).append('\n');
            }
            out.close();
            err.close();
            try {
                p.waitFor();
            } catch (Throwable ignore) {
            }
        } catch (Throwable t) {
            return "ERR " + t.getClass().getSimpleName();
        }
        return sb.toString().trim();
    }
}
