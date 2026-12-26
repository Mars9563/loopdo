# Sourced after DB_URL is set: moves the password out of the address into PGPASSWORD, so it never stands in a command line
# (any program of any user can read those while psql runs).
if [[ $DB_URL =~ ^([a-z]+://[^:/@]+):([^@]*)@(.*)$ ]]; then
  DB_URL="${BASH_REMATCH[1]}@${BASH_REMATCH[3]}"
  PGPASSWORD=$(printf '%b' "${BASH_REMATCH[2]//%/\\x}") # it is percent-encoded in an address
  export PGPASSWORD
fi
