package cc.tonyhook.davidia.core.tenant;

record CreateAccount(String username, String password) {
    @Override
    public String toString() {
        return "CreateAccount[username=" + username + "]";
    }
}
