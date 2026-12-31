# Source from the application root. Retain the operator's other TCP destinations.
export ESA390_S48_ROOT="$PWD"
export ESA390_S48_USERS="${ESA390_S48_USERS-MAIN,HGLABPLH}"
case ",${ESA390_TCPIP_ALLOWED-}," in
  *,127.0.0.1:7048,*) ;;
  *) ESA390_TCPIP_ALLOWED="${ESA390_TCPIP_ALLOWED:+$ESA390_TCPIP_ALLOWED,}127.0.0.1:7048" ;;
esac
export ESA390_TCPIP_ALLOWED
