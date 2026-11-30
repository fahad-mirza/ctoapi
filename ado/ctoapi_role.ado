*! ctoapi_role 1.4.13  30nov2026  Fahad Mirza
*! ctoapi role roleid [, group(#)]   -- a role's permissions (GET /api/v2/roles/{roleId})
program define ctoapi_role, rclass
    version 17
    syntax anything(name=role id="role ID") [, GROUP(integer -1) VERbose]
    local role : subinstr local role `"""' "", all
    local role = strtrim(`"`role'"')
    local args `""role=`role'""'
    if `group' >= 0      local args `"`args' "group=`group'""'
    if "`verbose'" != "" local args `"`args' "verbose=1""'
    _ctoapi_jcall role `args'
    return add
end
