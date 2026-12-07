{
  description = "Development environment for opkode";

  inputs = {
    nixpkgs.url = "github:NixOS/nixpkgs/nixpkgs-unstable";
  };

  outputs =
    { nixpkgs, ... }:
    let
      systems = [
        "x86_64-linux"
        "aarch64-linux"
        "x86_64-darwin"
        "aarch64-darwin"
      ];
      forEachSystem = nixpkgs.lib.genAttrs systems;
    in
    {
      devShells = forEachSystem (
        system:
        let
          pkgs = import nixpkgs { inherit system; };
          jdk25 = pkgs.jdk25;
        in
        {
          default = pkgs.mkShell {
            packages = [
              jdk25
            ];

            env = {
              JAVA_HOME = "${jdk25.home}";
              JDK25_HOME = "${jdk25.home}";
            };

            shellHook = ''
              echo "opkode dev shell: $(java -version 2>&1 | head -n 1)"
            '';
          };
        }
      );
    };
}
