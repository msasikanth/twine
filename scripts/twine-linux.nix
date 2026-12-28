{ pkgs ? import <nixpkgs> { } }:

pkgs.mkShell {
  packages = [ pkgs.jdk21 pkgs.binutils ];

  shellHook = ''
    export LD_LIBRARY_PATH="${pkgs.lib.makeLibraryPath [
      pkgs.libglvnd
      pkgs.libx11
      pkgs.fontconfig
      pkgs.stdenv.cc.cc.lib
      pkgs.glib
      pkgs.libsecret
      pkgs.udev
      pkgs.libva
      pkgs.libdrm
    ]}''${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
  '';
}
