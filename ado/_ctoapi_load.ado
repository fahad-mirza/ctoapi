*! _ctoapi_load 1.4.12  29nov2026  Fahad Mirza
*! Runs a ctoapi Java call that creates a dataset, in memory or in a named frame.
*! Usage: _ctoapi_load "<frame>" "<clear>" "<replace>" method "arg" "arg" ...
program define _ctoapi_load, rclass
    version 17
    gettoken frame   0 : 0
    gettoken clear   0 : 0
    gettoken replace 0 : 0
    gettoken method  0 : 0

    if `"`frame'"' != "" & `"`frame'"' != `"`c(frame)'"' {
        capture confirm name `frame'
        if _rc {
            di as err `"frame(`frame'): invalid frame name"'
            exit 198
        }
        capture frame `frame': describe, short
        if !_rc {
            if "`replace'" == "" {
                di as err "frame {bf:`frame'} already exists; add {bf:replace} to overwrite it"
                exit 110
            }
            frame drop `frame'
        }
        frame create `frame'
        capture noisily frame `frame': _ctoapi_jcall `method' `0'
        local rc = _rc
        if `rc' {
            * nothing half-made is left behind
            capture frame drop `frame'
            exit `rc'
        }
        return add
        frame `frame' {
            if c(k) > 0 quietly compress
        }
    }
    else {
        if "`clear'" == "" & c(changed) {
            di as err "no; dataset in memory has changed since last saved"
            di as err "{p 4 4 2}add {bf:clear} to replace it, or {bf:frame(}{it:name}{bf:)} to load into a new frame{p_end}"
            exit 4
        }
        * the data in memory is set aside first, so that a failed call (wrong form ID, no network,
        * Break) gives it back instead of leaving memory empty
        local held 0
        if c(k) > 0 {
            capture preserve
            local held = (_rc == 0)
        }
        clear
        capture noisily _ctoapi_jcall `method' `0'
        local rc = _rc
        if `rc' {
            if !`held' clear
            exit `rc'
        }
        return add
        if `held' restore, not
        if c(k) > 0 quietly compress
    }
end
